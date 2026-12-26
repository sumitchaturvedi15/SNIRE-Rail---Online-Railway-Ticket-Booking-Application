package com.railwayBooking.Filter;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.test.util.ReflectionTestUtils;

import com.railwayBooking.Util.JwtUtil;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

import java.util.Date;

class JwtFilterTest {

    private static final String SECRET =
            "unit-test-only-jwt-signing-secret-must-be-at-least-32-bytes-long";

    private JwtFilter jwtFilter;

    @BeforeEach
    void setUp() {
        JwtUtil jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRET);
        jwtFilter = new JwtFilter();
        ReflectionTestUtils.setField(jwtFilter, "jwtUtil", jwtUtil);
    }

    private String makeToken(String username, String role) {
        return Jwts.builder()
                .subject(username)
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 3600000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes()))
                .compact();
    }

    @Test
    @DisplayName("Should allow public paths like /auth/login and /tatkal/window-status without JWT")
    void testPublicPaths() {
        MockServerWebExchange ex = MockServerWebExchange.from(
                MockServerHttpRequest.get("/tatkal/window-status?trainNumber=12951").build());

        final boolean[] called = { false };
        jwtFilter.filter(ex, e -> {
            called[0] = true;
            return Mono.empty();
        }).block();

        assertTrue(called[0]);
    }

    @Test
    @DisplayName("Should allow USER to call /tatkal/book and block USER from /train/seed-demo")
    void testRoleBasedGatewayAuthorization() {
        String userToken = makeToken("rahul", "USER");

        MockServerWebExchange tatkalEx = MockServerWebExchange.from(
                MockServerHttpRequest.post("/tatkal/book")
                        .header("Authorization", "Bearer " + userToken)
                        .build());
        final boolean[] tatkalAllowed = { false };
        jwtFilter.filter(tatkalEx, e -> {
            tatkalAllowed[0] = true;
            return Mono.empty();
        }).block();
        assertTrue(tatkalAllowed[0]);

        MockServerWebExchange seedEx = MockServerWebExchange.from(
                MockServerHttpRequest.post("/train/seed-demo")
                        .header("Authorization", "Bearer " + userToken)
                        .build());
        jwtFilter.filter(seedEx, e -> Mono.empty()).block();
        assertEquals(403, seedEx.getResponse().getStatusCode().value());

        MockServerWebExchange stationsEx = MockServerWebExchange.from(
                MockServerHttpRequest.get("/train/stations?q=kat")
                        .header("Authorization", "Bearer " + userToken)
                        .build());
        final boolean[] stationsAllowed = { false };
        jwtFilter.filter(stationsEx, e -> {
            stationsAllowed[0] = true;
            return Mono.empty();
        }).block();
        assertTrue(stationsAllowed[0]);

        MockServerWebExchange eventsEx = MockServerWebExchange.from(
                MockServerHttpRequest.get("/train/events")
                        .header("Authorization", "Bearer " + userToken)
                        .build());
        jwtFilter.filter(eventsEx, e -> Mono.empty()).block();
        assertEquals(403, eventsEx.getResponse().getStatusCode().value());
    }
}
