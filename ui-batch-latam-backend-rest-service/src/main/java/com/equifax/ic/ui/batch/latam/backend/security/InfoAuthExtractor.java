package com.equifax.ic.ui.batch.latam.backend.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Component
public class InfoAuthExtractor {

    public List<String> getOrganizations() {
        Jwt principal = getPrincipal();

        if (principal != null) {
            return ((List<String>) principal.getClaims().get("organizations"))
                    .stream()
                    .filter(organization -> organization.startsWith("EFX_IC_ORG_"))
                    .map(organization -> organization.substring(11))
                    .collect(Collectors.toList());
        }
        // Return no organizations
        return Collections.emptyList();
    }

    public String getUserId() {
        return getStringClaim("UserId");
    }

    public String getUserName() {
        return getStringClaim("name");
    }

    public String getUserGivenName() {
        String userGivenName = "";
        Jwt principal = getPrincipal();
        if (principal != null) {
            userGivenName = principal.getClaim("given_name");
        }

        return userGivenName;
    }

    public String getUID() {
        String userUID = "";
        Jwt principal = getPrincipal();
        if (principal != null) {
            userUID = principal.getClaim("uid");
        }

        return userUID;
    }

    private Jwt getPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof Jwt jwt ? jwt : null;
    }

    private String getStringClaim(String claimName) {
        Jwt principal = getPrincipal();
        if (principal == null) {
            return "";
        }
        Object value = principal.getClaims().get(claimName);
        return value instanceof String ? (String) value : null;
    }

    public boolean isAdminToken() {
        Jwt principal = getPrincipal();
        if (principal == null || !(principal.getClaims().get("roles") instanceof List<?> roles)) {
            return false;
        }
        return roles.stream().filter(String.class::isInstance).map(String.class::cast)
                .anyMatch(role -> role.contains("BATCH_ADMIN"));
    }

}
