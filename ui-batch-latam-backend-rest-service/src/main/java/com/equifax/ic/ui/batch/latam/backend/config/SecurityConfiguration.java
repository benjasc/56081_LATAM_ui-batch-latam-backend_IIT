package com.equifax.ic.ui.batch.latam.backend.config;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.StaticHeadersWriter;

import java.util.Arrays;

/**
 * Enables OpenID Connect authorization with a provider, by default it utilizes Okta.
 * Can easily be swapped to a different provider by modifying the application configuration
 *
 * @author Carlos Nolazco
 * @since 3.0.0
 */
@Configuration
@ConditionalOnProperty(value = "ic.security.enabled", matchIfMissing = true)
public class SecurityConfiguration {

    @Value("${security.roles:LATAM_UI_BATCH_USER,LATAM_UI_BATCH_ADMIN}")
    private String[] roles;
    /**
     * Create a GrantedAuthoritiesConverter bean for JWT
     *
     * @return The granted authorities converter bean
     */
    @Primary
    @Bean
    public JwtGrantedAuthoritiesConverter grantedAuthoritiesConverter() {
        // Create JwtGrantedAuthoritiesConverter
        JwtGrantedAuthoritiesConverter grantedAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();

        // Set custom properties
        grantedAuthoritiesConverter.setAuthorityPrefix("");
        grantedAuthoritiesConverter.setAuthoritiesClaimName("roles");

        return grantedAuthoritiesConverter;
    }

    /**
     * Create a JwtAuthenticationConverter bean that reads claims and authorities
     *
     * @return The authentication converter bean
     */
    @Primary
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        // Create JwtAuthenticationConverter
        JwtAuthenticationConverter jwtAuthenticationConverter = new JwtAuthenticationConverter();

        // Configure granted authorities converter
        jwtAuthenticationConverter.setJwtGrantedAuthoritiesConverter(grantedAuthoritiesConverter());

        return jwtAuthenticationConverter;
    }

    /**
     * Spring Security method.
     *
     * @param http HttpSecurity object
     * @throws Exception When the service fails to configure security
     */
    @Bean
    public SecurityFilterChain configure(HttpSecurity http) throws Exception {

        http.cors(AbstractHttpConfigurer::disable)
                .headers(headers -> headers
                        .addHeaderWriter(new StaticHeadersWriter(
                                "Content-Security-Policy",
                                "default-src 'none'")))
                .sessionManagement(sessionManagement -> sessionManagement
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorizeRequests -> authorizeRequests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/*", "/manage/*", "/v2/api-docs", "/v3/api-docs")
                        .permitAll()
                        .anyRequest()
                        .hasAnyAuthority(getRoles()))
                .csrf(AbstractHttpConfigurer::disable)
                .oauth2ResourceServer(oauth2ResourceServer -> oauth2ResourceServer.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(this.jwtAuthenticationConverter())));

        return http.build();
    }

    private String[] getRoles() {
        return Arrays.stream(roles)
                .map(role -> "EFX_IC_ROLE_" + role)
                .toArray(String[]::new);
    }

}
