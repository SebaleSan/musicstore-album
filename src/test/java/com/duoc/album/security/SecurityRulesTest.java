package com.duoc.album.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.duoc.album.controller.StatusController;

@WebMvcTest(controllers = StatusController.class, properties = {
        "jwt.secret=test-secret-with-at-least-32-bytes!!",
        "jwt.issuer=musicstore-user"
})
@Import({SecurityConfig.class, JwtConfig.class})
class SecurityRulesTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void statusIsPublic() throws Exception {
        mockMvc.perform(get("/api/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void anonymousReadIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/items"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/items"));
    }

    @Test
    void invalidTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/items").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void userCanRead() throws Exception {
        mockMvc.perform(get("/api/items").with(withRole("USER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void userCannotWrite() throws Exception {
        mockMvc.perform(post("/api/items").with(withRole("USER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.path").value("/api/items"));
    }

    @Test
    void adminCanWrite() throws Exception {
        mockMvc.perform(post("/api/items").with(withRole("ADMIN")))
                .andExpect(status().isNotFound());
    }

    private static RequestPostProcessor withRole(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
