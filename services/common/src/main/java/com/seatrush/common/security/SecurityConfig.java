package com.seatrush.common.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Each service validates the Keycloak JWT itself, so nothing depends on the gateway being the only way in. */
@Configuration
@EnableMethodSecurity
@EnableConfigurationProperties(SecurityConfig.PublicPaths.class)
public class SecurityConfig {

    @ConfigurationProperties("seatrush.security.public")
    public record PublicPaths(List<String> get, List<String> post) {
        public PublicPaths {
            get = get == null ? List.of() : get;
            post = post == null ? List.of() : post;
        }
    }

    @Bean
    SecurityFilterChain api(HttpSecurity http, PublicPaths open) throws Exception {
        return http
                .csrf(csrf -> csrf.disable()) // Bearer tokens only, no cookies to forge.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    auth.requestMatchers("/actuator/health/**", "/actuator/prometheus", "/v3/api-docs/**",
                            "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll();
                    if (!open.get().isEmpty()) {
                        auth.requestMatchers(HttpMethod.GET, open.get().toArray(String[]::new)).permitAll();
                    }
                    if (!open.post().isEmpty()) {
                        auth.requestMatchers(HttpMethod.POST, open.post().toArray(String[]::new)).permitAll();
                    }
                    auth.anyRequest().authenticated();
                })
                .oauth2ResourceServer(o -> o.jwt(jwt -> jwt.jwtAuthenticationConverter(keycloakRoles())))
                .build();
    }

    /** Maps Keycloak's realm_access.roles claim to ROLE_* authorities. */
    static JwtAuthenticationConverter keycloakRoles() {
        var converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Map<String, Object> realm = jwt.getClaimAsMap("realm_access");
            if (realm == null || !(realm.get("roles") instanceof List<?> roles)) {
                return List.of();
            }
            return roles.stream()
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role.toString().toUpperCase(Locale.ROOT)))
                    .map(org.springframework.security.core.GrantedAuthority.class::cast)
                    .toList();
        });
        return converter;
    }
}
