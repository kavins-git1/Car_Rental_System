package com.carrental.security;

import com.carrental.config.AppSettings;
import com.carrental.repository.UserRepository;
import com.carrental.enums.States.Account;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.*;

@Configuration
public class SecurityConfig {
    @Bean PasswordEncoder passwords() { return new BCryptPasswordEncoder(12); }

    @Bean SecretKeySpec key(AppSettings settings) {
        if (settings.jwtSecret() == null || settings.jwtSecret().getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 bytes");
        }
        return new SecretKeySpec(settings.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean JwtEncoder encoder(SecretKeySpec key) { return new NimbusJwtEncoder(new ImmutableSecret<>(key)); }

    @Bean JwtDecoder decoder(SecretKeySpec key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("car-rental"));
        return decoder;
    }

    @Bean CorsConfigurationSource corsConfigurationSource(AppSettings settings) {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(settings.frontend()));
        config.setAllowCredentials(true);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Requested-With"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    SecurityFilterChain filter(HttpSecurity http, UserRepository users,
                                    org.springframework.jdbc.core.JdbcTemplate jdbc) throws Exception {
        return http.cors(cors -> {}).csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(reg -> reg
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/cars/**", "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/auth/**", "/api/payments/webhook").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/bookings/**", "/api/payments/**").hasRole("CUSTOMER")
                .requestMatchers("/api/users/me").authenticated()
                .anyRequest().denyAll())
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((req, res, ex) -> reject(res, 401, "Please sign in"))
                .accessDeniedHandler((req, res, ex) -> reject(res, 403, "Access denied")))
            .oauth2ResourceServer(oauth -> oauth.jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                var user = users.findById(Long.parseLong(token.getSubject()))
                    .filter(account -> account.status == Account.ACTIVE)
                    .orElseThrow(() -> new BadCredentialsException("Account unavailable"));
                Long active = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM refresh_tokens WHERE family = ? AND user_id = ? AND revoked = FALSE AND expires_at > CURRENT_TIMESTAMP",
                    Long.class, token.getClaimAsString("sid"), user.id);
                if (active == null || active == 0) throw new BadCredentialsException("Session expired");
                return new JwtAuthenticationToken(token, List.of(new SimpleGrantedAuthority("ROLE_" + user.role)));
            }))).build();
    }

    private static void reject(HttpServletResponse response, int status, String message) throws java.io.IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.getWriter().write("{\"message\":\"" + message + "\"}");
    }
}
