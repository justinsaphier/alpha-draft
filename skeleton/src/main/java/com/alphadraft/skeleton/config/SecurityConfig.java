package com.alphadraft.skeleton.config;

import com.alphadraft.skeleton.auth.AccountLookup;
import com.alphadraft.skeleton.auth.JwtAuthenticationFilter;
import com.alphadraft.skeleton.auth.TokenService;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

// Who may call what. This backend check is the real enforcement; the React UI hiding admin
// buttons (SCRUM-45) is only a convenience.
//   POST /auth/refresh                any signed-in user (swaps a valid token for a fresh one)
//   /auth/**                          anyone (sign-up and sign-in)
//   GET /stocks, GET /stocks/{id}     any signed-in user
//   POST, PUT, DELETE on /stocks      ADMIN only
//   GET /prices/**                    any signed-in user
//   POST /prices/refresh              ADMIN only
//   /leagues/**                       any signed-in user (creating and joining leagues, drafting, calls, standings)
//   /leagues/{id}/manage/**           the league's commissioner or ADMIN; LeagueManageController checks (403)
//   GET /invites/{code}               anyone (what an invite link is for, shown before sign-in)
//   POST /invites/{code}/join         any signed-in user
//   /profile/**, /users/**, /trophies any signed-in user (profiles, password change, trophy table)
//   /admin/**                         ADMIN only (site stats, and any league)
//   /auth/forgot-password, /auth/reset-password are part of /auth/** (anyone)
//   GET /health                       anyone (uptime pings; also keeps the database active)
//   /prices/scheduled                 no sign-in; the controller checks the X-Cron-Token header instead
// No token or a bad token -> 401. Signed in without the needed role -> 403.
@Configuration
public class SecurityConfig {

    static final String FRONTEND_ORIGIN = "http://localhost:5173";

    // accounts is missing only in web-layer test slices, which have no database; the filter then
    // trusts the role in the token.
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, TokenService tokenService,
                                                   ObjectProvider<AccountLookup> accounts) throws Exception {
        http
                .cors(Customizer.withDefaults())
                // Tokens travel in the Authorization header, not in cookies, so CSRF does not apply.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .exceptionHandling(errors -> errors.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // Listed before /auth/** so a missing or stale token is a 401 here.
                        .requestMatchers(HttpMethod.POST, "/auth/refresh").authenticated()
                        .requestMatchers("/auth/**", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/health").permitAll()
                        .requestMatchers("/prices/scheduled").permitAll()
                        .requestMatchers(HttpMethod.GET, "/stocks", "/stocks/**").authenticated()
                        .requestMatchers(HttpMethod.GET, "/prices/**").authenticated()
                        .requestMatchers(HttpMethod.POST, "/prices/refresh").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/invites/*").permitAll()
                        .requestMatchers("/invites/**").authenticated()
                        .requestMatchers("/leagues", "/leagues/**").authenticated()
                        .requestMatchers("/profile", "/profile/**", "/users/**", "/trophies").authenticated()
                        .requestMatchers("/admin/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/stocks", "/stocks/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/stocks/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/stocks/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .addFilterBefore(new JwtAuthenticationFilter(tokenService, accounts.getIfAvailable()),
                        UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    // Replaces the old CorsConfig. CORS has to be handled by Spring Security now, otherwise the
    // browser's preflight request is rejected before it reaches Spring MVC. app.cors.allowed-origin-patterns
    // (comma-separated, e.g. http://localhost:[*]) adds origins by pattern; the dev profile uses it so the
    // frontend may run on any local port. Production leaves it empty.
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${app.cors.allowed-origin:" + FRONTEND_ORIGIN + "}") String origin,
            @Value("${app.cors.allowed-origin-patterns:}") String originPatterns) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(origin));
        List<String> patterns = Arrays.stream(originPatterns.split(","))
                .map(String::trim).filter(pattern -> !pattern.isEmpty()).toList();
        if (!patterns.isEmpty()) {
            config.setAllowedOriginPatterns(patterns);
        }
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}