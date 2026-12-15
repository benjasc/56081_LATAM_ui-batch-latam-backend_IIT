package com.equifax.ic.ui.batch.latam.backend.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InfoAuthExtractorTest {
    private final InfoAuthExtractor extractor = new InfoAuthExtractor();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void extractsUserClaimsAndExistingAdminRoleConvention() {
        authenticate(Jwt.withTokenValue("token").header("alg", "none")
                .claim("UserId", "user-1").claim("name", "User Name")
                .claim("roles", List.of("EFX_IC_ROLE_LATAM_UI_BATCH_USER", "EFX_IC_ROLE_BATCH_ADMIN")).build());
        assertEquals("user-1", extractor.getUserId());
        assertEquals("User Name", extractor.getUserName());
        assertTrue(extractor.isAdminToken());
    }

    @Test
    void handlesMissingAndInvalidClaimsWithoutGrantingAdmin() {
        authenticate(Jwt.withTokenValue("token").header("alg", "none")
                .claim("UserId", 42).claim("name", List.of("wrong-type")).claim("roles", "BATCH_ADMIN").build());
        assertNull(extractor.getUserId());
        assertNull(extractor.getUserName());
        assertFalse(extractor.isAdminToken());
        authenticate(Jwt.withTokenValue("token").header("alg", "none").claim("sub", "user").build());
        assertNull(extractor.getUserId());
        assertNull(extractor.getUserName());
        assertFalse(extractor.isAdminToken());
    }

    @Test
    void handlesNonJwtAuthentication() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("user", "credentials"));
        assertEquals("", extractor.getUserId());
        assertEquals("", extractor.getUserName());
        assertFalse(extractor.isAdminToken());
    }

    private static void authenticate(Jwt jwt) {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }
}
