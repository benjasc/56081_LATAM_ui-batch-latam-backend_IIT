package com.equifax.ic.ui.batch.latam.backend.service.impl;

import com.equifax.ic.ui.batch.latam.backend.domain.dto.Organization;
import com.equifax.ic.ui.batch.latam.backend.domain.dto.Orchestration;
import com.equifax.ic.ui.batch.latam.backend.domain.exception.InterconnectInternalException;
import com.equifax.ic.ui.batch.latam.backend.client.ConfiguratorClient;
import com.equifax.ic.ui.batch.latam.backend.security.InfoAuthExtractor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BasicOrganizationServiceTest {

    private final ConfiguratorClient client = mock(ConfiguratorClient.class);
    private final BasicOrganizationService service = new BasicOrganizationService(new InfoAuthExtractor(), client);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void convertsTokenOrganizationsToDtos() throws InterconnectInternalException {
        authenticateWithOrganizations(List.of("short", "EFX_IC_ORG_arfirst", "OTHER_ORGANIZATION",
                "EFX_IC_ORG_pesecond", "EFX_IC_ORG_arfirst"));
        when(client.getAccessToken()).thenReturn("access-token");
        when(client.getOrchestrations("arfirst", "access-token")).thenReturn(List.of(new Orchestration("flow1")));
        when(client.getOrchestrations("pesecond", "access-token")).thenReturn(List.of(new Orchestration("flow2")));

        List<Organization> organizations = service.processingOrganizations();

        assertEquals(List.of("arfirst", "pesecond", "arfirst"),
                organizations.stream().map(Organization::getName).collect(Collectors.toList()));
        assertEquals("{\"name\":\"arfirst\",\"orchestrations\":[{\"name\":\"flow1\"}]}",
                new ObjectMapper().valueToTree(organizations.get(0)).toString());
        assertEquals("flow2", organizations.get(1).getOrchestrations().get(0).getName());
        verify(client).getAccessToken();
    }

    @Test
    void returnsEmptyListWhenTokenHasNoOrganizations() throws InterconnectInternalException {
        authenticateWithOrganizations(List.of());

        assertTrue(service.processingOrganizations().isEmpty());
        verifyNoInteractions(client);
    }

    @Test
    void returnsEmptyListWhenUnauthenticated() throws InterconnectInternalException {
        SecurityContextHolder.clearContext();

        assertTrue(service.processingOrganizations().isEmpty());
        verifyNoInteractions(client);
    }

    private void authenticateWithOrganizations(List<String> organizations) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("organizations", organizations)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
