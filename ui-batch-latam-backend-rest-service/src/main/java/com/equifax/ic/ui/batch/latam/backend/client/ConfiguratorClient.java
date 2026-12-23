package com.equifax.ic.ui.batch.latam.backend.client;

import com.equifax.ic.ui.batch.latam.backend.domain.dto.Orchestration;
import com.equifax.ic.ui.batch.latam.backend.domain.exception.InterconnectInternalException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.codec.CodecException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientException;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class ConfiguratorClient {
    private static final Logger LOGGER = LoggerFactory.getLogger(ConfiguratorClient.class);

    private final WebClient webClient;
    private final String configuratorUri;
    private final String authUri;
    private final String clientId;
    private final String clientSecret;
    private final String grantType;
    private final Duration timeout;
    

    public ConfiguratorClient(
            WebClient.Builder webClientBuilder,
            @Value("${service.configurator.uri:}") String configuratorUri,
            @Value("${service.ic.auth.uri:}") String authUri,
            @Value("${service.ic.auth.clientId:}") String clientId,
            @Value("${service.ic.auth.clientSecret:}") String clientSecret,
            @Value("${service.ic.auth.grantType:}") String grantType,
            @Value("${service.configurator.timeout-seconds:30}") long timeoutSeconds) {
        this.webClient = webClientBuilder.build();
        this.configuratorUri = configuratorUri;
        this.authUri = authUri;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.grantType = grantType;
        if (timeoutSeconds <= 0) {
            throw new IllegalArgumentException("service.configurator.timeout-seconds must be positive");
        }
        this.timeout = Duration.ofSeconds(timeoutSeconds);
    }

    public String getAccessToken() throws InterconnectInternalException {
        requireProperty(authUri, "service.ic.auth.uri");
        requireProperty(clientId, "service.ic.auth.clientId");
        requireProperty(clientSecret, "service.ic.auth.clientSecret");
        requireProperty(grantType, "service.ic.auth.grantType");
        try {
            JsonNode response = webClient.post()
                    .uri(authUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(BodyInserters.fromFormData("grant_type", grantType)
                            .with("client_id", clientId)
                            .with("client_secret", clientSecret))
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(timeout);
            if (response == null) {
                throw new IllegalStateException("Token response is empty");
            }
            JsonNode token = response.path("access_token");
            if (!token.isTextual()) {
                throw new IllegalStateException("Token response does not contain an access token");
            }
            String tokenValue = token.textValue();
            if (tokenValue == null || tokenValue.isBlank()) {
                throw new IllegalStateException("Token response does not contain an access token");
            }
            return tokenValue;
        } catch (WebClientException | CodecException | IllegalStateException e) {
            throw new InterconnectInternalException("Could not obtain an API access token", e);
        }
    }

    public List<Orchestration> getOrchestrations(String organizationName, String accessToken)
            throws InterconnectInternalException {
        String variable = variableFor(organizationName);
        requireProperty(configuratorUri, "service.configurator.uri");
        try {
            List<Orchestration> orchestrations = fetchOrchestrations(variable, accessToken);
            if (orchestrations.isEmpty() && variable.contains("banco")) {
                orchestrations = fetchOrchestrations(variable.replace("banco", "bco"), accessToken);
            }
            if (orchestrations.isEmpty()) {
                LOGGER.error("No orchestrations found for organization {}", organizationName);
            }
            return orchestrations;
        } catch (WebClientException | CodecException | IllegalStateException e) {
            throw new InterconnectInternalException("Could not load orchestrations for organization " + organizationName, e);
        }
    }

    private List<Orchestration> fetchOrchestrations(String variable, String accessToken) {
        try {
            JsonNode response = webClient.method(HttpMethod.GET)
                    .uri(configuratorUri)
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("bu", "latam", "variable", variable))
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(timeout);
            if (response == null) {
                throw new IllegalStateException("Configurator response is empty");
            }
            if (!response.isObject()) {
                throw new IllegalStateException("Configurator response must be a JSON object");
            }
            List<Orchestration> orchestrations = new ArrayList<>();
            response.fieldNames().forEachRemaining(name -> orchestrations.add(new Orchestration(name)));
            return orchestrations;
        } catch (WebClientResponseException.NotFound e) {
            return List.of();
        }
    }

    private static String variableFor(String organizationName) throws InterconnectInternalException {
        if (!StringUtils.hasText(organizationName)) {
            throw new InterconnectInternalException("Organization name must not be blank");
        }
        String upperName = organizationName.toUpperCase(Locale.ROOT);
        String region;
        if (upperName.startsWith("EC") || upperName.startsWith("PE") || upperName.startsWith("CL")) {
            region = "pa";
        } else if (upperName.startsWith("AR") || upperName.startsWith("PY") || upperName.startsWith("UY")) {
            region = "ar";
        } else {
            throw new InterconnectInternalException("Unsupported organization country: " + organizationName);
        }
        return "batchlatam.ic." + region + "." + organizationName.toLowerCase(Locale.ROOT);
    }

    private static void requireProperty(String value, String propertyName) throws InterconnectInternalException {
        if (!StringUtils.hasText(value)) {
            throw new InterconnectInternalException("Missing required property: " + propertyName);
        }
    }
}
