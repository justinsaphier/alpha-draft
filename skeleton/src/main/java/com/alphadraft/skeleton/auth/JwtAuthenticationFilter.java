package com.alphadraft.skeleton.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

// Reads "Authorization: Bearer <token>" and, if the token is valid, marks the request as
// signed in (as ROLE_PLAYER or ROLE_ADMIN). A missing, expired or tampered token leaves the
// request anonymous; SecurityConfig then answers 401 for any endpoint that needs a signed-in user.
//
// With an AccountLookup, the token must also still speak for a real account: the account exists
// and the token is not older than its last password change. The role then comes from the account,
// so a role change applies at once. Without one (web-layer test slices) the token's role is used.
//
// Deliberately not a @Component: Spring Boot would otherwise also register it as a plain
// servlet filter. SecurityConfig creates it and adds it to the security filter chain.
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenService tokenService;
    private final AccountLookup accounts;

    public JwtAuthenticationFilter(TokenService tokenService) {
        this(tokenService, null);
    }

    public JwtAuthenticationFilter(TokenService tokenService, AccountLookup accounts) {
        this.tokenService = tokenService;
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            authenticate(header.substring(BEARER_PREFIX.length()).trim());
        }
        chain.doFilter(request, response);
    }

    private void authenticate(String token) {
        Claims claims;
        try {
            claims = tokenService.parse(token);
        } catch (JwtException | IllegalArgumentException e) {
            return; // Invalid token: stay anonymous.
        }
        String tokenRole = claims.get(TokenService.ROLE_CLAIM, String.class);
        if (claims.getSubject() == null || tokenRole == null) {
            return;
        }
        String role = currentRole(claims, tokenRole);
        if (role == null) {
            return;
        }
        var authentication = new UsernamePasswordAuthenticationToken(
                claims.getSubject(), null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }

    // The role to sign the request in with, or null to leave it anonymous.
    private String currentRole(Claims claims, String tokenRole) {
        if (accounts == null) {
            return tokenRole;
        }
        Optional<AccountLookup.Account> account;
        try {
            account = accounts.find(claims.getSubject());
        } catch (RuntimeException e) {
            // The database did not answer, so every endpoint is about to fail anyway. Keep the token's
            // word rather than answer 401, which would sign the player out over an outage.
            log.debug("Account check skipped, the database did not answer: {}", e.getMessage());
            return tokenRole;
        }
        Date issued = claims.getIssuedAt();
        Instant issuedAt = issued == null ? null : issued.toInstant();
        if (account.isEmpty() || !account.get().accepts(issuedAt)) {
            return null;
        }
        return account.get().role().name();
    }
}
