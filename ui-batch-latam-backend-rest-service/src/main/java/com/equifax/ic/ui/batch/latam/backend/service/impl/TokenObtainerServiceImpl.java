package com.equifax.ic.ui.batch.latam.backend.service.impl;

import com.equifax.ic.ui.batch.latam.backend.config.AuthProperties;
import com.equifax.ic.ui.batch.latam.backend.domain.exception.TokenException;
import com.equifax.ic.ui.batch.latam.backend.service.TokenObtainerService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;


import java.time.Duration;

/**
 * Implementation of the TokenObtainerService
 */
@Slf4j
@Service
public class TokenObtainerServiceImpl implements TokenObtainerService {
    private final Mono<String> cachedTokenMono;

    /**
     * The constructor includes the builder to execute the webclient request and the properties associated to the service
     * @param webClientBuilder web client builder
     * @param authProperties properties for the token request
     *
     */
    public TokenObtainerServiceImpl(
            WebClient.Builder webClientBuilder,
            AuthProperties authProperties
    ) {
        Mono<String> fetchTokenMono = webClientBuilder
                .baseUrl(authProperties.getUri())
                .build()
                .post().headers(headers -> {
                    headers.add(HttpHeaders.AUTHORIZATION,
                            "Basic " + authProperties.getAuthHeader());
                    headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
                })
                .body(BodyInserters.fromFormData("grant_type", authProperties.getGrantType())
                        .with("scope", authProperties.getScope()))
                .retrieve()
                .bodyToMono(JsonNode.class).map(tokenResponse -> {
                    JsonNode tokenNode = tokenResponse.get("access_token");
                    if (tokenNode == null || tokenNode.isNull()) {
                        throw new TokenException("Error loading apigee token");
                    }
                    return tokenNode.textValue();
                })
                .doOnSubscribe(s -> log.info("Loading token from apigee"))
                .doOnSuccess(t -> log.info("Apigee token loaded"))
                .doOnError(e -> log.error("Error loading apigee token", e));

        this.cachedTokenMono = fetchTokenMono.cache(
                Duration.ofMinutes(authProperties.getConfig().getTokenTtlInMins())
        );
    }

    @Override
    public String getAccessToken() {
        return this.cachedTokenMono.block();
    }

}
