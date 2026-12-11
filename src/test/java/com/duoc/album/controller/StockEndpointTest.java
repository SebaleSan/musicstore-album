package com.duoc.album.controller;

import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.web.server.ResponseStatusException;

import com.duoc.album.dto.StockItem;
import com.duoc.album.model.Album;
import com.duoc.album.security.JwtConfig;
import com.duoc.album.security.SecurityConfig;
import com.duoc.album.service.AlbumService;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

@WebMvcTest(controllers = AlbumController.class, properties = {
        "jwt.secret=" + StockEndpointTest.SECRET,
        "jwt.issuer=musicstore-user",
        "jwt.service-issuer=musicstore-order"
})
@Import({SecurityConfig.class, JwtConfig.class})
@DisplayName("Stock decrease endpoint")
class StockEndpointTest {

    static final String SECRET = "test-secret-with-at-least-32-bytes!!";
    private static final String PATH = "/api/albums/stock/decrease";
    private static final String BODY = "{\"items\":[{\"albumId\":3,\"quantity\":2}]}";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AlbumService albumService;

    private RequestPostProcessor serviceToken;
    private RequestPostProcessor userToken;
    private RequestPostProcessor adminToken;
    private JwtEncoder encoder;
    private Album uroboros;

    @BeforeEach
    void setUp() {
        serviceToken = jwt().authorities(new SimpleGrantedAuthority("ROLE_ORDER_SERVICE"));
        userToken = jwt().authorities(new SimpleGrantedAuthority("ROLE_USER"));
        adminToken = jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(
                new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        uroboros = Album.builder().idAlbum(3L).artist("Dir en grey").title("Uroboros").genre("Progressive Metal")
                .price(44990L).stock(3).build();
    }

    @AfterEach
    void tearDown() {
        verifyNoMoreInteractions(albumService);
    }

    @Test
    @DisplayName("Should decrease the stock for the order service and return the albums with their price")
    void shouldDecreaseStockForOrderService() throws Exception {
        given(albumService.decreaseStock(List.of(new StockItem(3L, 2)))).willReturn(List.of(uroboros));

        mockMvc.perform(post(PATH).with(serviceToken).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idAlbum").value(3))
                .andExpect(jsonPath("$[0].price").value(44990))
                .andExpect(jsonPath("$[0].stock").value(3));

        then(albumService).should().decreaseStock(List.of(new StockItem(3L, 2)));
    }

    @Test
    @DisplayName("Should accept a real token signed by the order service")
    void shouldAcceptRealOrderServiceToken() throws Exception {
        given(albumService.decreaseStock(anyList())).willReturn(List.of(uroboros));

        mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, bearer("musicstore-order", "ORDER_SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());

        then(albumService).should().decreaseStock(anyList());
    }

    @Test
    @DisplayName("Should not accept a token from an unknown issuer")
    void shouldNotAcceptUnknownIssuer() throws Exception {
        mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, bearer("someone-else", "ORDER_SERVICE"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should not let a customer decrease stock directly")
    void shouldNotLetCustomerDecreaseStock() throws Exception {
        mockMvc.perform(post(PATH).with(userToken).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Should not let a customer token signed by the user service decrease stock")
    void shouldNotLetRealCustomerTokenDecreaseStock() throws Exception {
        mockMvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, bearer("musicstore-user", "USER"))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Should not let an admin decrease stock")
    void shouldNotLetAdminDecreaseStock() throws Exception {
        mockMvc.perform(post(PATH).with(adminToken).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Should not decrease stock without a token")
    void shouldNotDecreaseStockWithoutToken() throws Exception {
        mockMvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should return a conflict with the reason when the stock is not enough")
    void shouldReturnConflictWhenStockIsNotEnough() throws Exception {
        given(albumService.decreaseStock(anyList()))
                .willThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Stock insuficiente para Nil: quedan 1"));

        mockMvc.perform(post(PATH).with(serviceToken).contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Stock insuficiente para Nil: quedan 1"));

        then(albumService).should().decreaseStock(anyList());
    }

    @Test
    @DisplayName("Should not accept an empty list or a quantity lower than one")
    void shouldNotAcceptInvalidItems() throws Exception {
        mockMvc.perform(post(PATH).with(serviceToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.items").value("Debe indicar al menos un álbum"));

        mockMvc.perform(post(PATH).with(serviceToken).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"albumId\":3,\"quantity\":0}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields['items[0].quantity']").value("La cantidad debe ser al menos 1"));
    }

    private String bearer(String issuer, String role) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("caller")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .claim("roles", List.of(role))
                .build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
