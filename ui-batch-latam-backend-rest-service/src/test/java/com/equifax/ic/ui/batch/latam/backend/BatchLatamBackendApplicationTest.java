package com.equifax.ic.ui.batch.latam.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://127.0.0.1:1/jwks",
        "service.ic.auth.uri=http://127.0.0.1:1/token",
        "service.ic.auth.auth-header=dGVzdDp0ZXN0",
        "service.ic.auth.grant-type=client_credentials",
        "service.ic.auth.scope=test",
        "service.ic.auth.config.token-ttl-in-mins=10"
})
class BatchLatamBackendApplicationTest {

    @Test
    void contextLoads() {
    }
}
