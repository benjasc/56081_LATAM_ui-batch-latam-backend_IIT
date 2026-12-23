package com.equifax.ic.ui.batch.latam.backend.client;

import com.equifax.ic.ui.batch.latam.backend.domain.dto.Orchestration;
import com.equifax.ic.ui.batch.latam.backend.domain.dto.Organization;
import com.equifax.ic.ui.batch.latam.backend.domain.exception.InterconnectInternalException;
import com.equifax.ic.ui.batch.latam.backend.security.InfoAuthExtractor;
import com.equifax.ic.ui.batch.latam.backend.service.impl.BasicOrganizationService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.web.reactive.function.client.WebClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ConfiguratorClientTest {
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicReference<Request> tokenRequest = new AtomicReference<>();
    private final AtomicReference<Request> configuratorRequest = new AtomicReference<>();
    private final AtomicBoolean firstConfiguratorRequestNotFound = new AtomicBoolean();
    private final AtomicBoolean firstConfiguratorRequestEmpty = new AtomicBoolean();
    private final AtomicInteger configuratorRequestCount = new AtomicInteger();
    private final List<String> configuratorBodies = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private ConfiguratorClient client;
    private int tokenStatus;
    private int configuratorStatus;
    private String tokenResponse;
    private String configuratorResponse;

    @BeforeEach
    void setUp() throws IOException {
        tokenStatus = 200;
        configuratorStatus = 200;
        tokenResponse = "{\"access_token\":\"issued-token\"}";
        configuratorResponse = "{\"ualaclick01\":{\"request\":{}},\"another\":{}}";
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> respond(exchange, tokenRequest, tokenStatus, tokenResponse, null));
        server.createContext("/config", exchange -> {
            configuratorRequestCount.incrementAndGet();
            int status = firstConfiguratorRequestNotFound.getAndSet(false) ? 404 : configuratorStatus;
            String body = firstConfiguratorRequestEmpty.getAndSet(false) ? "{}" : configuratorResponse;
            respond(exchange, configuratorRequest, status, body, configuratorBodies);
        });
        server.start();
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        client = new ConfiguratorClient(WebClient.builder(), baseUrl + "/config", baseUrl + "/token",
                "test client+id", "test&secret=+", "client_credentials", 5);
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @ParameterizedTest
    @CsvSource({"eccompany,pa,eccompany", "PEcompany,pa,pecompany", "CLICSAFEGCP,pa,clicsafegcp",
            "ARiCaLaU,ar,aricalau", "PYcompany,ar,pycompany", "uycompany,ar,uycompany"})
    void requestsOrchestrationsUsingCountryRoute(String organization, String region, String expectedName) throws Exception {
        String token = client.getAccessToken();
        List<Orchestration> result = client.getOrchestrations(organization, token);

        assertEquals("issued-token", token);
        assertEquals("POST", tokenRequest.get().method());
        assertNull(tokenRequest.get().authorization());
        assertTrue(tokenRequest.get().contentType().startsWith("application/x-www-form-urlencoded"));
        assertEquals(Map.of("grant_type", "client_credentials",
                "client_id", "test client+id", "client_secret", "test&secret=+"),
                decodeForm(tokenRequest.get().body()));
        assertEquals("GET", configuratorRequest.get().method());
        assertEquals("Bearer issued-token", configuratorRequest.get().authorization());
        assertTrue(configuratorRequest.get().contentType().startsWith("application/json"));
        JsonNode body = objectMapper.readTree(configuratorRequest.get().body());
        assertEquals("latam", body.path("bu").textValue());
        assertEquals("batchlatam.ic." + region + "." + expectedName, body.path("variable").textValue());
        assertEquals(List.of("ualaclick01", "another"), result.stream().map(Orchestration::getName).toList());
    }

    @Test
    void rejectsUnsupportedCountry() {
        assertThrows(InterconnectInternalException.class, () -> client.getOrchestrations("BRcompany", "token"));
    }

    @Test
    void rejectsInvalidTokenResponse() {
        tokenResponse = "{}";
        assertThrows(InterconnectInternalException.class, () -> client.getAccessToken());
        tokenStatus = 500;
        assertThrows(InterconnectInternalException.class, () -> client.getAccessToken());
        tokenStatus = 404;
        assertThrows(InterconnectInternalException.class, () -> client.getAccessToken());
    }

    @Test
    void rejectsEmptyTokenResponseWithExplicitCause() {
        tokenResponse = "";
        InterconnectInternalException exception = assertThrows(InterconnectInternalException.class, client::getAccessToken);
        assertTrue(exception.getCause() instanceof IllegalStateException);
        assertEquals("Token response is empty", exception.getCause().getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "{\"access_token\":null}", "{\"access_token\":123}",
            "{\"access_token\":\"\"}", "{\"access_token\":\" \"}"})
    void rejectsNullNonTextualAndBlankAccessTokens(String response) {
        tokenResponse = response;
        InterconnectInternalException exception = assertThrows(InterconnectInternalException.class, client::getAccessToken);
        assertTrue(exception.getCause() instanceof IllegalStateException);
        assertEquals("Token response does not contain an access token", exception.getCause().getMessage());
    }

    @Test
    void rejectsEmptyConfiguratorResponseWithExplicitCause() {
        configuratorResponse = "";
        InterconnectInternalException exception = assertThrows(InterconnectInternalException.class,
                () -> client.getOrchestrations("aricalau", "token"));
        assertTrue(exception.getCause() instanceof IllegalStateException);
        assertEquals("Configurator response is empty", exception.getCause().getMessage());
    }

    @Test
    void rejectsJsonNullConfiguratorResponse() {
        configuratorResponse = "null";
        InterconnectInternalException exception = assertThrows(InterconnectInternalException.class,
                () -> client.getOrchestrations("aricalau", "token"));
        assertTrue(exception.getCause() instanceof IllegalStateException);
        assertEquals("Configurator response must be a JSON object", exception.getCause().getMessage());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void continuesProcessingAfterMissingOrchestrations(CapturedOutput output) throws Exception {
        firstConfiguratorRequestNotFound.set(true);
        InfoAuthExtractor extractor = mock(InfoAuthExtractor.class);
        when(extractor.getOrganizations()).thenReturn(List.of("arfirst", "pesecond"));
        BasicOrganizationService service = new BasicOrganizationService(extractor, client);

        List<Organization> organizations = service.processingOrganizations();

        assertEquals(2, organizations.size());
        assertEquals("arfirst", organizations.get(0).getName());
        assertTrue(organizations.get(0).getOrchestrations().isEmpty());
        assertEquals("pesecond", organizations.get(1).getName());
        assertEquals(List.of("ualaclick01", "another"),
                organizations.get(1).getOrchestrations().stream().map(Orchestration::getName).toList());
        assertEquals(2, configuratorRequestCount.get());
        assertTrue(output.getOut().contains("No orchestrations found for organization arfirst"));
        assertTrue(output.getOut().contains("ERROR"));
    }

    @ParameterizedTest
    @CsvSource({"true", "false"})
    void retriesBancoWithBcoWhenOriginalLookupHasNoResults(boolean notFound) throws Exception {
        firstConfiguratorRequestNotFound.set(notFound);
        firstConfiguratorRequestEmpty.set(!notFound);
        InfoAuthExtractor extractor = mock(InfoAuthExtractor.class);
        when(extractor.getOrganizations()).thenReturn(List.of("ARBanCoUno"));
        BasicOrganizationService service = new BasicOrganizationService(extractor, client);

        List<Organization> organizations = service.processingOrganizations();

        assertEquals("ARBanCoUno", organizations.get(0).getName());
        assertEquals(List.of("ualaclick01", "another"),
                organizations.get(0).getOrchestrations().stream().map(Orchestration::getName).toList());
        assertEquals(2, configuratorRequestCount.get());
        assertEquals("batchlatam.ic.ar.arbancouno",
                objectMapper.readTree(configuratorBodies.get(0)).path("variable").textValue());
        assertEquals("batchlatam.ic.ar.arbcouno",
                objectMapper.readTree(configuratorBodies.get(1)).path("variable").textValue());
    }

    @Test
    void doesNotRetryBancoWhenOriginalLookupSucceeds() throws Exception {
        assertEquals(2, client.getOrchestrations("CLBANCO", "token").size());
        assertEquals(1, configuratorRequestCount.get());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void logsAndReturnsEmptyAfterBothBancoLookupsFail(CapturedOutput output) throws Exception {
        configuratorStatus = 404;

        assertTrue(client.getOrchestrations("CLBANCO", "token").isEmpty());
        assertEquals(2, configuratorRequestCount.get());
        assertTrue(output.getOut().contains("No orchestrations found for organization CLBANCO"));
    }

    @Test
    void propagatesServerErrorOnFallback() {
        firstConfiguratorRequestNotFound.set(true);
        configuratorStatus = 500;

        assertThrows(InterconnectInternalException.class, () -> client.getOrchestrations("CLBANCO", "token"));
        assertEquals(2, configuratorRequestCount.get());
    }

    @Test
    void rejectsMissingClientCredentialsBeforeMakingRequest() {
        ConfiguratorClient missingId = new ConfiguratorClient(WebClient.builder(), "http://127.0.0.1:1/config",
                "http://127.0.0.1:1/token", "", "secret", "client_credentials", 5);
        ConfiguratorClient missingSecret = new ConfiguratorClient(WebClient.builder(), "http://127.0.0.1:1/config",
                "http://127.0.0.1:1/token", "client", "", "client_credentials", 5);

        assertThrows(InterconnectInternalException.class, missingId::getAccessToken);
        assertThrows(InterconnectInternalException.class, missingSecret::getAccessToken);
        assertNull(tokenRequest.get());
    }

    @Test
    void rejectsInvalidAndFailedConfiguratorResponses() {
        configuratorResponse = "[]";
        assertThrows(InterconnectInternalException.class, () -> client.getOrchestrations("aricalau", "token"));
        configuratorResponse = "{";
        assertThrows(InterconnectInternalException.class, () -> client.getOrchestrations("aricalau", "token"));
        configuratorStatus = 500;
        assertThrows(InterconnectInternalException.class, () -> client.getOrchestrations("aricalau", "token"));
    }

    private static void respond(HttpExchange exchange, AtomicReference<Request> request, int status, String body,
                                List<String> requestBodies)
            throws IOException {
        request.set(new Request(exchange.getRequestMethod(),
                exchange.getRequestHeaders().getFirst("Authorization"),
                exchange.getRequestHeaders().getFirst("Content-Type"),
                new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
        if (requestBodies != null) {
            requestBodies.add(request.get().body());
        }
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        try (var output = exchange.getResponseBody()) {
            output.write(response);
        }
    }

    private static Map<String, String> decodeForm(String body) {
        return Arrays.stream(body.split("&"))
                .map(field -> field.split("=", 2))
                .collect(Collectors.toMap(
                        field -> URLDecoder.decode(field[0], StandardCharsets.UTF_8),
                        field -> URLDecoder.decode(field[1], StandardCharsets.UTF_8)));
    }

    private record Request(String method, String authorization, String contentType, String body) {
    }
}
