package com.equifax.ic.ui.batch.latam.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class AuthPropertiesTest {

    @Test
    void bindsPropertiesAndDoesNotExposeCredentialsInToString() {
        MapConfigurationPropertySource source = new MapConfigurationPropertySource(Map.of(
                "service.ic.auth.uri", "https://example.test/token",
                "service.ic.auth.auth-header", "test-credential",
                "service.ic.auth.grant-type", "client_credentials",
                "service.ic.auth.scope", "test-scope",
                "service.ic.auth.config.token-ttl-in-mins", "10"));

        AuthProperties properties = new Binder(source)
                .bind("service.ic.auth", Bindable.of(AuthProperties.class))
                .get();

        assertEquals("https://example.test/token", properties.getUri());
        assertEquals("test-credential", properties.getAuthHeader());
        assertEquals("client_credentials", properties.getGrantType());
        assertEquals("test-scope", properties.getScope());
        assertEquals(10L, properties.getConfig().getTokenTtlInMins());
        assertFalse(properties.toString().contains("test-credential"));
    }
}
