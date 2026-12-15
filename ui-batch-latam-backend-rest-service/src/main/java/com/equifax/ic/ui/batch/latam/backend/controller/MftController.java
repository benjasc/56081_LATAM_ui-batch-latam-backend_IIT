package com.equifax.ic.ui.batch.latam.backend.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/mft")
public class MftController {
    private static final Logger LOGGER = LoggerFactory.getLogger(MftController.class);
    private final String apiKey;

    public MftController(@Value("${service.ic.files.api_key:}") String apiKey) {
        this.apiKey = apiKey;
    }

    @GetMapping(value = "/session", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> getApiKey(@AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid bearer token is required");
        }
        if (apiKey.isBlank()) {
            LOGGER.error("MFT API key is not configured in service.ic.files.api_key");
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "MFT API key is not configured");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(apiKey);
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ProblemDetail> handleRequestFailure(ResponseStatusException exception) {
        return ResponseEntity.status(exception.getStatusCode())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .cacheControl(CacheControl.noStore())
                .body(exception.getBody());
    }
}
