package com.equifax.ic.ui.batch.latam.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.micrometer.metrics.test.autoconfigure.AutoConfigureMetrics;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureTestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ActiveProfiles("test")
@AutoConfigureMetrics
@AutoConfigureTestRestTemplate
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.servlet.context-path=/ui-batch-latam-backend",
        "management.endpoints.web.base-path=/manage",
        "management.endpoints.web.exposure.include=health,info,metrics,prometheus"
})
class ManagementEndpointsTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @LocalServerPort
    private int port;

    @Test
    void managementEndpointsAreAccessibleWithoutToken() {
        ResponseEntity<String> health = get("/manage/health");
        assertEquals(HttpStatus.OK, health.getStatusCode());
        assertTrue(health.getBody().contains("\"status\":\"UP\""));
        assertEquals(HttpStatus.OK, get("/manage/info").getStatusCode());
        assertEquals(HttpStatus.OK, get("/manage/metrics").getStatusCode());
        assertEquals(HttpStatus.OK, get("/manage/prometheus").getStatusCode());
    }

    @Test
    void unknownManagementPathReturnsNotFoundAndApplicationRemainsProtected() {
        assertEquals(HttpStatus.NOT_FOUND, get("/manage/not-an-endpoint").getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, get("/api/organizations").getStatusCode());
        assertEquals(HttpStatus.UNAUTHORIZED, get("/error").getStatusCode());
    }

    private ResponseEntity<String> get(String path) {
        return restTemplate.getForEntity("http://127.0.0.1:" + port + "/ui-batch-latam-backend" + path, String.class);
    }
}
