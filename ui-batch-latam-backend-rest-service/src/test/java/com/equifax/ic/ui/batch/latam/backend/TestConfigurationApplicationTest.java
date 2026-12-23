package com.equifax.ic.ui.batch.latam.backend;

import com.google.api.gax.core.CredentialsProvider;
import com.google.cloud.spring.secretmanager.SecretManagerTemplate;
import com.netflix.discovery.EurekaClient;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class TestConfigurationApplicationTest {

    @Autowired
    private ConfigurableEnvironment environment;
    @Autowired
    private ApplicationContext context;

    @Test
    void loadsTestPropertiesWithoutLocalProfile() {
        assertEquals("http://127.0.0.1:1/issuer",
                environment.getProperty("spring.security.oauth2.resourceserver.jwt.issuer-uri"));
        assertEquals("http://127.0.0.1:1/config", environment.getProperty("service.configurator.uri"));
        assertEquals("test-client", environment.getProperty("service.ic.auth.clientId"));
        assertEquals("test-secret", environment.getProperty("service.ic.auth.clientSecret"));
        assertEquals("10", environment.getProperty("service.ic.auth.config.token-ttl-in-mins"));
        assertEquals("client_credentials", environment.getProperty("service.ic.auth.grantType"));
        assertFalse(environment.getPropertySources().stream()
                .anyMatch(source -> source.getName().contains("application-local.properties")));
        assertEquals("false", environment.getProperty("spring.cloud.gcp.core.enabled"));
        assertEquals("false", environment.getProperty("spring.cloud.gcp.secretmanager.enabled"));
        assertEquals("false", environment.getProperty("eureka.client.enabled"));
        assertEquals(0, context.getBeansOfType(EurekaClient.class).size());
        assertEquals(0, context.getBeansOfType(CredentialsProvider.class).size());
        assertEquals(0, context.getBeansOfType(SecretManagerTemplate.class).size());
    }
}
