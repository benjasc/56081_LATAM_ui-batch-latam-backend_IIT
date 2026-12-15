package com.equifax.ic.ui.batch.latam.backend.controller;

import com.equifax.ic.ui.batch.latam.backend.domain.dto.Organization;
import com.equifax.ic.ui.batch.latam.backend.domain.exception.InterconnectInternalException;
import com.equifax.ic.ui.batch.latam.backend.service.OrganizationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/organizations")
public class OrganizationController {
    private static final Logger LOGGER = LoggerFactory.getLogger(OrganizationController.class);

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @GetMapping
    public List<Organization> getOrganizations(@AuthenticationPrincipal Jwt jwt)
            throws InterconnectInternalException {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid bearer token is required");
        }
        return organizationService.processingOrganizations();
    }

    @ExceptionHandler(InterconnectInternalException.class)
    public ProblemDetail handleOrganizationFailure(InterconnectInternalException exception) {
        LOGGER.error("Unable to retrieve organizations", exception);
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Unable to retrieve organizations");
    }
}
