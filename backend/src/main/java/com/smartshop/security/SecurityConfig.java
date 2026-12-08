package com.smartshop.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final CorsProperties corsProperties;

    public SecurityConfig(
        JwtAuthenticationFilter jwtAuthenticationFilter,
        RestAuthenticationEntryPoint authenticationEntryPoint,
        RestAccessDeniedHandler accessDeniedHandler,
        CorsProperties corsProperties
    ) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.authenticationEntryPoint = authenticationEntryPoint;
        this.accessDeniedHandler = accessDeniedHandler;
        this.corsProperties = corsProperties;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint(authenticationEntryPoint)
                .accessDeniedHandler(accessDeniedHandler)
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/auth/register",
                    "/api/v1/auth/login",
                    "/api/v1/auth/google/callback",
                    "/api/v1/auth/forgot-password",
                    "/api/v1/auth/reset-password"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/google/url", "/api/v1/auth/reset-password/verify").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/stores/{id}", "/api/v1/stores/{storeId}/followers/count").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/users/me/videos").hasAnyRole("CUSTOMER", "SELLER")
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/users/{userId}/profile",
                    "/api/v1/users/{userId}/videos",
                    "/api/v1/users/{userId}/followers",
                    "/api/v1/users/{userId}/following"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/categories").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/products", "/api/v1/products/search", "/api/v1/products/{id}").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/social/posts/me").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/products/{productId}/reviews",
                    "/api/v1/products/{productId}/reviews/summary",
                    "/api/v1/stores/{storeId}/reviews",
                    "/api/v1/stores/{storeId}/reviews/summary",
                    "/api/v1/videos/feed",
                    "/api/v1/videos/{videoId}",
                    "/api/v1/videos/{videoId}/comments",
                    "/api/v1/videos/{videoId}/comments/{commentId}/replies",
                    "/api/v1/social/feed",
                    "/api/v1/social/posts/{postId}",
                    "/api/v1/social/posts/{postId}/comments",
                    "/api/v1/social/comments/{commentId}/replies"
                ).permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/social/posts").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/social/posts/{postId}").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/social/posts/{postId}").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/social/posts/{postId}/reaction").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/social/posts/{postId}/reaction").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/social/posts/{postId}/comments").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.PUT, "/api/v1/social/comments/{commentId}").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/social/comments/{commentId}").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/social/posts/{postId}/shares").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/social/reports").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/vouchers", "/api/v1/vouchers/{code}").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/payments/vnpay/ipn").permitAll()
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/v1/seller/**").hasRole("SELLER")
                .requestMatchers(HttpMethod.GET, "/api/v1/shipping-providers").hasAnyRole("SELLER", "ADMIN")
                .requestMatchers("/api/v1/users/me", "/api/v1/users/me/avatar", "/api/v1/users/me/password").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/users/{userId}/follow").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/users/{userId}/follow").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers("/api/v1/account/email-verification/**").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers("/api/v1/account/email-change/**").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/videos").hasAnyRole("CUSTOMER", "SELLER")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/videos/{videoId}").hasAnyRole("CUSTOMER", "SELLER")
                .requestMatchers(HttpMethod.POST, "/api/v1/videos/{videoId}/likes").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/videos/{videoId}/likes").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/videos/{videoId}/comments").hasAnyRole("CUSTOMER", "SELLER")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/videos/{videoId}/comments/{commentId}").hasAnyRole("CUSTOMER", "SELLER")
                .requestMatchers(HttpMethod.POST, "/api/v1/seller-applications").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.GET, "/api/v1/stores/{storeId}/follow/status").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.POST, "/api/v1/stores/{storeId}/follow").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.DELETE, "/api/v1/stores/{storeId}/follow").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.PUT, "/api/v1/seller-applications/*/cancel").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.PUT, "/api/v1/seller-orders/*/cancel").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.POST, "/api/v1/seller-orders/*/returns").hasRole("CUSTOMER")
                .requestMatchers("/api/v1/returns", "/api/v1/returns/**").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.POST, "/api/v1/payments/vnpay/create", "/api/v1/payments/vnpay/retry").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.GET, "/api/v1/payments/vnpay/return-verify").hasRole("CUSTOMER")
                .requestMatchers("/api/v1/addresses", "/api/v1/addresses/**").hasRole("CUSTOMER")
                .requestMatchers("/api/v1/reviews", "/api/v1/reviews/**").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.GET, "/api/v1/orders/{orderId}/review-status").hasRole("CUSTOMER")
                .requestMatchers("/api/v1/conversations", "/api/v1/conversations/**").hasAnyRole("CUSTOMER", "SELLER", "ADMIN")
                .requestMatchers("/api/v1/ai/**").hasRole("CUSTOMER")
                .requestMatchers(HttpMethod.GET, "/api/v1/seller-applications/me").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").authenticated()
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> origins = corsProperties.getAllowedOrigins().stream()
            .filter(origin -> origin != null && !origin.isBlank() && !"*".equals(origin.trim()))
            .toList();

        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept"));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(
        AuthenticationConfiguration authenticationConfiguration
    ) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
