package com.duoc.album.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.duoc.album.dto.AlbumRequest;
import com.duoc.album.error.ResourceNotFoundException;
import com.duoc.album.model.Album;
import com.duoc.album.security.JwtConfig;
import com.duoc.album.security.SecurityConfig;
import com.duoc.album.service.AlbumService;

@WebMvcTest(controllers = AlbumController.class, properties = {
        "jwt.secret=test-secret-with-at-least-32-bytes!!",
        "jwt.issuer=musicstore-user"
})
@Import({SecurityConfig.class, JwtConfig.class})
class AlbumControllerTest {

    private static final String VALID_ALBUM = """
            {"artist":"Boris","title":"Pink","year":2005,"genre":"Stoner Rock","price":31990,"stock":69}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AlbumService albumService;

    @Test
    void userCanListAlbums() throws Exception {
        given(albumService.findAll()).willReturn(List.of(sampleAlbum()));

        mockMvc.perform(get("/api/albums").with(client()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idAlbum").value(1))
                .andExpect(jsonPath("$[0].title").value("Pink"));
    }

    @Test
    void anonymousCanListAlbums() throws Exception {
        given(albumService.findAll()).willReturn(List.of(sampleAlbum()));

        mockMvc.perform(get("/api/albums"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Pink"));
    }

    @Test
    void anonymousCannotCreateAlbum() throws Exception {
        mockMvc.perform(post("/api/albums").contentType(MediaType.APPLICATION_JSON).content(VALID_ALBUM))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Credenciales inválidas o ausentes"));
    }

    @Test
    void userCannotCreateAlbum() throws Exception {
        mockMvc.perform(post("/api/albums").with(client())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ALBUM))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Acceso denegado"));
    }

    @Test
    void userCannotDeleteAlbum() throws Exception {
        mockMvc.perform(delete("/api/albums/1").with(client()))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanCreateAlbum() throws Exception {
        given(albumService.create(any(AlbumRequest.class))).willReturn(sampleAlbum());

        mockMvc.perform(post("/api/albums").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ALBUM))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idAlbum").value(1));
    }

    @Test
    void createRejectsMissingRequiredFields() throws Exception {
        mockMvc.perform(post("/api/albums").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"artist\":\"Boris\",\"title\":\"Pink\",\"price\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Solicitud inválida"))
                .andExpect(jsonPath("$.fields.genre").value("El género es obligatorio"))
                .andExpect(jsonPath("$.fields.stock").value("El stock es obligatorio"));
    }

    @Test
    void unknownAlbumReturnsNotFound() throws Exception {
        given(albumService.findById(99L)).willThrow(new ResourceNotFoundException("Álbum no encontrado con id: 99"));

        mockMvc.perform(get("/api/albums/99").with(client()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Álbum no encontrado con id: 99"));
    }

    @Test
    void adminCanUpdateAlbum() throws Exception {
        given(albumService.update(eq(1L), any(AlbumRequest.class))).willReturn(sampleAlbum());

        mockMvc.perform(put("/api/albums/1").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ALBUM))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Pink"));
    }

    @Test
    void userCannotUpdateAlbum() throws Exception {
        mockMvc.perform(put("/api/albums/1").with(client())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_ALBUM))
                .andExpect(status().isForbidden());

        then(albumService).should(never()).update(any(), any());
    }

    @Test
    void adminCanDeleteAlbum() throws Exception {
        mockMvc.perform(delete("/api/albums/1").with(admin()))
                .andExpect(status().isNoContent());

        then(albumService).should().delete(1L);
    }

    @Test
    void updateRejectsNegativePriceAndStockAndYearOutOfRange() throws Exception {
        mockMvc.perform(put("/api/albums/1").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"artist\":\"Boris\",\"title\":\"Pink\",\"year\":1850,\"genre\":\"Stoner Rock\",\"price\":-1,\"stock\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.price").value("El precio no puede ser negativo"))
                .andExpect(jsonPath("$.fields.stock").value("El stock no puede ser negativo"))
                .andExpect(jsonPath("$.fields.year").value("El año debe ser mayor o igual a 1900"));

        then(albumService).should(never()).update(any(), any());
    }

    @Test
    void createRejectsTooLongTitle() throws Exception {
        mockMvc.perform(post("/api/albums").with(admin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_ALBUM.replace("\"Pink\"", "\"" + "x".repeat(151) + "\"")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.title").value("El título no puede tener más de 150 caracteres"));
    }

    @Test
    void malformedJsonReturnsBadRequest() throws Exception {
        mockMvc.perform(post("/api/albums").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"artist\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("JSON con formato incorrecto"));
    }

    @Test
    void nonNumericIdReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/albums/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Valor inválido para el parámetro 'id'"));
    }

    private static Album sampleAlbum() {
        return Album.builder()
                .idAlbum(1L)
                .artist("Boris")
                .title("Pink")
                .year(2005)
                .genre("Stoner Rock")
                .price(31990L)
                .stock(69)
                .build();
    }

    private static RequestPostProcessor client() {
        return jwt().jwt(token -> token.subject("client")).authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject("admin")).authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
