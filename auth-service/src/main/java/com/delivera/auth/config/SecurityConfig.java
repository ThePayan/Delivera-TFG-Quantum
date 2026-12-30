package com.delivera.auth.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.delivera.auth.security.jwt.JwtService;
import com.delivera.client.core.SecurityConfigurer;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {


    private static final String[] SWAGGER_PATHS = {
        "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs/**", "/webjars/**"
    };

    @Value("${app.api-prefix}")
    private String api;

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, 
                        SecurityConfigurer configurer, JwtService jwtService ) throws Exception {
        
        configurer.applyIssuer(http, jwtService);
        http
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .csrf(AbstractHttpConfigurer::disable)
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> {
                auth.requestMatchers(SWAGGER_PATHS).permitAll();
                // Internal
                auth.requestMatchers(HttpMethod.POST, api + "/internal/auth/register").permitAll();
                auth.requestMatchers(api + "/internal/auth/seed/register").permitAll(); // Only in dev
                auth.requestMatchers(api + "/internal/auth/register").permitAll();
                auth.requestMatchers(HttpMethod.PUT,api + "/internal/auth/username").permitAll();
                auth.requestMatchers(HttpMethod.DELETE,api + "/internal/auth/user").permitAll();
                auth.requestMatchers(HttpMethod.DELETE,api + "/internal/auth/user/**").permitAll();
                auth.requestMatchers(HttpMethod.DELETE,api +"/internal/admin/auth-service/*").permitAll();

                auth.requestMatchers(HttpMethod.POST,api + "/auth/switch-company").authenticated();
                auth.requestMatchers(HttpMethod.PUT,api + "/auth/password").authenticated();
                auth.requestMatchers(HttpMethod.DELETE,api + "/auth/device/others").permitAll();
                auth.requestMatchers(HttpMethod.POST,api + "/auth/refresh").permitAll();
                auth.requestMatchers(HttpMethod.GET,api + "/auth/device").permitAll();
                auth.requestMatchers(HttpMethod.GET,api + "/auth/logout").permitAll();
                auth.requestMatchers(HttpMethod.POST,api + "/auth/login").permitAll();
                auth.requestMatchers(HttpMethod.PUT,api + "/auth/device/others/revoke").permitAll();
                //auth.requestMatchers(api + "/auth/**").permitAll();
                auth.requestMatchers(api + "/.well-known/jwks.json").permitAll();

                // health-check
                auth.requestMatchers("/actuator/health/**").permitAll();

                auth.anyRequest().denyAll();
            });
            

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(
            Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList()
        );
        config.setAllowCredentials(true);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}

