package com.railwayBooking.Security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();

        // Skip internal Swagger and OpenAPI doc endpoints
        if (path.startsWith("/swagger-ui") || path.startsWith("/v3/api-docs")) {
            filterChain.doFilter(request, response);
            return;
        }

        // 1. Check header X-User-Role & X-User-Name (forwarded by API Gateway)
        String role = request.getHeader("X-User-Role");
        String username = request.getHeader("X-User-Name");

        // 2. If not present, look for JWT in Authorization header
        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || authHeader.isBlank()) {
            authHeader = request.getHeader("X-Auth-Token");
        }

        if ((role == null || role.isBlank()) && authHeader != null && !authHeader.isBlank()) {
            String token = authHeader.trim();
            while (token.toLowerCase().startsWith("bearer")) {
                token = token.substring(6).trim();
            }

            if (!token.isBlank()) {
                try {
                    SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
                    Claims claims = Jwts.parser()
                            .verifyWith(key)
                            .build()
                            .parseSignedClaims(token)
                            .getPayload();
                    role = claims.get("role", String.class);
                    username = claims.getSubject();
                } catch (Exception e) {
                    System.err.println("Could not parse JWT in ReservationService: " + e.getMessage());
                }
            }
        }

        // 3. Normalize role and set Authentication in SecurityContext
        if (role != null && !role.isBlank()) {
            String cleanRole = role.trim().toUpperCase();
            if (cleanRole.startsWith("ROLE_")) {
                cleanRole = cleanRole.substring(5);
            }

            List<GrantedAuthority> authorities = new ArrayList<>();
            authorities.add(new SimpleGrantedAuthority("ROLE_" + cleanRole));
            authorities.add(new SimpleGrantedAuthority(cleanRole));

            if ("ADMIN".equals(cleanRole)) {
                authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
                authorities.add(new SimpleGrantedAuthority("USER"));
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(
                            username != null && !username.isBlank() ? username : "user",
                            null,
                            authorities);

            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
        }

        filterChain.doFilter(request, response);
    }
}
