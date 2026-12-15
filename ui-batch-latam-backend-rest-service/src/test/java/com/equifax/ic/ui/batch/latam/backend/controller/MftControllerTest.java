package com.equifax.ic.ui.batch.latam.backend.controller;

import com.equifax.ic.ui.batch.latam.backend.config.SecurityConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = MftController.class, properties = "service.ic.files.api_key=fake-mft-test-key")
@Import(SecurityConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class MftControllerTest {
    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void returnsConfiguredKeyWithoutCachingOrLoggingIt(CapturedOutput output) throws Exception {
        when(jwtDecoder.decode("valid-token")).thenReturn(jwt("valid-token", "EFX_IC_ROLE_LATAM_UI_BATCH_USER"));

        mockMvc.perform(get("/api/mft/session").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/plain"))
                .andExpect(content().string("fake-mft-test-key"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
        assertFalse(output.getAll().contains("fake-mft-test-key"));
    }

    @Test
    void rejectsMissingInvalidAndWrongRoleTokens() throws Exception {
        when(jwtDecoder.decode("invalid-token")).thenThrow(new BadJwtException("Invalid token"));
        when(jwtDecoder.decode("wrong-role")).thenReturn(jwt("wrong-role", "OTHER_ROLE"));

        mockMvc.perform(get("/api/mft/session")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/mft/session").header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/mft/session").header(HttpHeaders.AUTHORIZATION, "Bearer wrong-role"))
                .andExpect(status().isForbidden());
    }

    @Test
    void returnsExplicitErrorForMissingOrBlankConfiguration() {
        for (String missingKey : List.of("", " ")) {
            MftController controller = new MftController(missingKey);
            ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                    () -> controller.getApiKey(jwt("valid-token", "EFX_IC_ROLE_LATAM_UI_BATCH_USER")));
            var response = controller.handleRequestFailure(exception);
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
            assertEquals("MFT API key is not configured", response.getBody().getDetail());
            assertEquals("no-store", response.getHeaders().getCacheControl());
        }
    }

    private static Jwt jwt(String token, String role) {
        return Jwt.withTokenValue(token).header("alg", "RS256").claim("roles", List.of(role)).build();
    }
}
