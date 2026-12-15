package com.equifax.ic.ui.batch.latam.backend.config;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;


/**
 * Pojo Class with the information to establish conecction via PingId
 */
@Configuration
@ConfigurationProperties(prefix = "service.ic.auth")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthProperties {
    private String scope;
    private String uri;
    @ToString.Exclude
    private String authHeader;
    private String grantType;
    private Config config;

    /**
     *  Configurations for the generation of the PingId token
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Config {
        private Long tokenTtlInMins;
    }
}