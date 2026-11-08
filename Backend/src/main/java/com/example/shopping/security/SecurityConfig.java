package com.example.shopping.security;

import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;

import com.example.shopping.ratelimiting.filter.RateLimitFilter;
import lombok.RequiredArgsConstructor;

/**
 * Cấu hình Spring Security cho API.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtDecoder jwtDecoder;
    private final JwtAuthenticationConverter jwtAuthenticationConverter;
    private final UserStatusFilter userStatusFilter;

    @Autowired(required = false)
    private RateLimitFilter rateLimitFilter;
    
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:4200"));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        config.setAllowedHeaders(List.of("*"));
        config.setExposedHeaders(List.of("Retry-After", "X-RateLimit-Limit", "X-RateLimit-Remaining"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session
                        -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                /* PUBLIC ENDPOINTS */
                .requestMatchers("/api/auth/register", "/api/auth/login").denyAll()
                .requestMatchers("/api/auth/**").permitAll()
                .requestMatchers("/api/face/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/users/*/avatar").permitAll()
                .requestMatchers(HttpMethod.POST,
                        "/api/public/rfq-invitations/resolve",
                        "/api/public/rfq-invitations/quotes").permitAll()
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()

                /* USER PROFILE & AVATAR */
                .requestMatchers(HttpMethod.GET, "/api/users/me").hasAnyRole("ADMIN", "USER", "CHECKER")
                .requestMatchers(HttpMethod.PUT, "/api/users/me").hasAnyRole("ADMIN", "USER", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/users/me/avatar").hasAnyRole("ADMIN", "USER", "CHECKER")

                /* SUPPLIERS & PROPOSALS & DOCUMENTS */
                .requestMatchers(HttpMethod.GET, "/api/suppliers", "/api/suppliers/*", "/api/suppliers/code/*").hasAnyRole("ADMIN", "USER")
                .requestMatchers("/api/suppliers/export/**", "/api/suppliers/export-all", "/api/suppliers/template").hasRole("ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/supplier-proposals").hasAnyRole("ADMIN", "USER", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/supplier-proposals").hasAnyRole("USER", "CHECKER")
                .requestMatchers("/api/supplier-proposals/**").hasAnyRole("ADMIN", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/supplier-documents/*/review").hasAnyRole("ADMIN", "CHECKER")
                .requestMatchers("/api/supplier-documents/**").hasAnyRole("ADMIN", "USER", "CHECKER")
                .requestMatchers(HttpMethod.GET, "/api/supplier-contracts", "/api/supplier-contracts/*/download").hasAnyRole("ADMIN", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/supplier-contracts").hasRole("ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/supplier-contracts/*").hasRole("ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/supplier-contracts/*").hasRole("ADMIN")

                /* PROCUREMENT TICKETS & TASKS & WORKFLOW */
                .requestMatchers(HttpMethod.GET, "/api/procurement/tasks", "/api/workflow/camunda/tasks").hasAnyRole("ADMIN", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/procurement/tasks/*/review", "/api/workflow/camunda/tasks/*/review").hasAnyRole("ADMIN", "CHECKER")
                .requestMatchers(HttpMethod.GET, "/api/purchase-orders").hasAnyRole("ADMIN", "USER", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/purchase-orders").hasAnyRole("USER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/purchase-orders/*/review").hasAnyRole("ADMIN", "CHECKER")
                .requestMatchers(HttpMethod.PATCH, "/api/purchase-orders/*/status").hasAnyRole("ADMIN", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/procurement/import").hasAnyRole("ADMIN", "USER")
                .requestMatchers(HttpMethod.POST, "/api/procurement/tickets", "/api/procurement/tickets/*/submit").hasAnyRole("ADMIN", "USER")
                .requestMatchers(HttpMethod.GET, "/api/procurement/tickets", "/api/procurement/tickets/page", "/api/procurement/tickets/*").hasAnyRole("ADMIN", "USER", "CHECKER")
                .requestMatchers(HttpMethod.GET, "/api/procurement/export/*", "/api/procurement/export-detail/*", "/api/procurement/export-all").hasAnyRole("ADMIN", "USER")
                .requestMatchers(HttpMethod.PUT, "/api/procurement/tickets/*").hasAnyRole("ADMIN", "USER")
                .requestMatchers(HttpMethod.DELETE, "/api/procurement/tickets/*").hasAnyRole("ADMIN", "USER")

                /* RFQ supplier invitations */
                .requestMatchers(HttpMethod.POST, "/api/rfqs/*/invitations/*/send-link").hasAnyRole("ADMIN", "USER")

                /* RFQ internal workflow */
                .requestMatchers(HttpMethod.GET, "/api/rfqs", "/api/rfqs/*")
                        .hasAnyRole("ADMIN", "USER", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/rfqs/*/decision")
                        .hasAnyRole("ADMIN", "CHECKER")
                .requestMatchers(HttpMethod.POST, "/api/rfqs",
                        "/api/rfqs/*/submit", "/api/rfqs/*/cancel", "/api/rfqs/*/close-quotes",
                        "/api/rfqs/*/comparison/start", "/api/rfqs/*/requote", "/api/rfqs/*/winners")
                        .hasAnyRole("ADMIN", "USER")
                .requestMatchers(HttpMethod.PUT, "/api/rfqs/*", "/api/rfqs/*/quotes/*/scores")
                        .hasAnyRole("ADMIN", "USER")

                /* COMPANY DOCUMENTS */
                .requestMatchers(HttpMethod.GET, "/api/company-documents", "/api/company-documents/*/download").hasAnyRole("ADMIN", "USER", "CHECKER")

                /* ADMIN WILDCARDS & SYSTEM */
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/camunda/**", "/engine-rest/**", "/actuator/**").hasRole("ADMIN")
                .requestMatchers("/api/users/**").hasRole("ADMIN")
                .requestMatchers("/api/suppliers/**").hasRole("ADMIN")
                .requestMatchers("/api/procurement/**", "/api/workflow/**").hasRole("ADMIN")
                .requestMatchers("/api/company-documents/**").hasRole("ADMIN")
                .anyRequest().hasRole("ADMIN")
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt
                .decoder(jwtDecoder)
                .jwtAuthenticationConverter(jwtAuthenticationConverter)
                )
                )
                .addFilterAfter(userStatusFilter, BearerTokenAuthenticationFilter.class);
        
        /* Register RateLimitFilter if bean exists */
        if (rateLimitFilter != null) {
            http.addFilterBefore(rateLimitFilter, BearerTokenAuthenticationFilter.class);
        }

        return http.build();
    }

    /*
     * FULL BFF OPTION — documentation only; the active filter chain above stays unchanged.
     *
     * A BFF uses the server session as browser authentication. Before enabling this option:
     * - Create one HttpSessionSecurityContextRepository bean and use that same bean in the
     *   login callback when saving the SecurityContext.
     * - Change STATELESS to IF_REQUIRED.
     * - Replace csrf(AbstractHttpConfigurer::disable) with:
     *       .csrf(csrf -> csrf.csrfTokenRepository(
     *           CookieCsrfTokenRepository.withHttpOnlyFalse()))
     * - Configure:
     *       .securityContext(context -> context.securityContextRepository(repository))
     * - Remove oauth2ResourceServer(...), because browser APIs will authenticate by session.
     *   Keep JwtDecoder and JwtAuthenticationConverter for validating the OIDC callback token
     *   and creating the session Authentication.
     * - Keep the existing authorizeHttpRequests role rules; derive the session Authentication
     *   from the validated Keycloak JWT so its roles still map through the converter.
     * - Ensure UserStatusFilter and rate limiting also work with session Authentication.
     *
     * Example bean (commented):
     *
     * @Bean
     * SecurityContextRepository bffSecurityContextRepository() {
     *     return new HttpSessionSecurityContextRepository();
     * }
     *
     * The BFF callback must call repository.saveContext(context, request, response).
     */
}
