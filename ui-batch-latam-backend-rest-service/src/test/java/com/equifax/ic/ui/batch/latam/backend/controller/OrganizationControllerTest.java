package com.equifax.ic.ui.batch.latam.backend.controller;

import com.equifax.ic.ui.batch.latam.backend.client.ConfiguratorClient;
import com.equifax.ic.ui.batch.latam.backend.config.SecurityConfiguration;
import com.equifax.ic.ui.batch.latam.backend.domain.dto.Orchestration;
import com.equifax.ic.ui.batch.latam.backend.domain.exception.InterconnectInternalException;
import com.equifax.ic.ui.batch.latam.backend.security.InfoAuthExtractor;
import com.equifax.ic.ui.batch.latam.backend.service.impl.BasicOrganizationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrganizationController.class)
@Import({SecurityConfiguration.class, BasicOrganizationService.class, InfoAuthExtractor.class})
class OrganizationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private ConfiguratorClient configuratorClient;

    @Test
    void returnsOrganizationsForValidatedBearerToken() throws Exception {
        when(jwtDecoder.decode("valid-token")).thenReturn(jwt("valid-token", "EFX_IC_ROLE_LATAM_UI_BATCH_USER"));
        when(configuratorClient.getAccessToken()).thenReturn("service-token");
        when(configuratorClient.getOrchestrations("aricalau", "service-token"))
                .thenReturn(List.of(new Orchestration("ualaclick01")));

        mockMvc.perform(get("/api/organizations").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$[0].name").value("aricalau"))
                .andExpect(jsonPath("$[0].orchestrations[0].name").value("ualaclick01"));

        verify(jwtDecoder).decode("valid-token");
    }

    @Test
    void rejectsMissingOrInvalidBearerToken() throws Exception {
        when(jwtDecoder.decode("invalid-token")).thenThrow(new BadJwtException("Invalid token"));

        mockMvc.perform(get("/api/organizations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/organizations").header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(configuratorClient);
    }

    @Test
    void rejectsTokensWithoutRequiredRole() throws Exception {
        when(jwtDecoder.decode("wrong-role")).thenReturn(jwt("wrong-role", "OTHER_ROLE"));

        mockMvc.perform(get("/api/organizations").header(HttpHeaders.AUTHORIZATION, "Bearer wrong-role"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(configuratorClient);
    }

    @Test
    void returnsErrorWhenOrganizationProcessingFails() throws Exception {
        when(jwtDecoder.decode("valid-token")).thenReturn(jwt("valid-token", "EFX_IC_ROLE_LATAM_UI_BATCH_USER"));
        when(configuratorClient.getAccessToken()).thenThrow(new InterconnectInternalException("upstream failure"));

        mockMvc.perform(get("/api/organizations").header(HttpHeaders.AUTHORIZATION, "Bearer valid-token"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("Unable to retrieve organizations"));
    }

    private static Jwt jwt(String token, String role) {
        return Jwt.withTokenValue(token)
                .header("alg", "RS256")
                .claim("roles", List.of(role))
                .claim("organizations", List.of("EFX_IC_ORG_aricalau"))
                .build();
    }
}
