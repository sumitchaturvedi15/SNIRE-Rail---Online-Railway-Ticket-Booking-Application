package com.railwayBooking.Filter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import com.railwayBooking.Util.JwtUtil;

import reactor.core.publisher.Mono;

@ExtendWith(MockitoExtension.class)
class JwtFilterMockitoTest {

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private GatewayFilterChain chain;

    @InjectMocks
    private JwtFilter jwtFilter;

    @Test
    @DisplayName("Should reject missing Authorization header on protected Tatkal booking route")
    void testMissingAuthHeaderReturns401() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/tatkal/book").build());

        jwtFilter.filter(exchange, chain).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        verify(chain, never()).filter(any());
    }

    @Test
    @DisplayName("Should reject invalid JWT token using mocked JwtUtil")
    void testInvalidTokenReturns401() {
        when(jwtUtil.validateToken("bad-token")).thenReturn(false);

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/reservation/my")
                        .header("Authorization", "Bearer bad-token")
                        .build());

        jwtFilter.filter(exchange, chain).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        verify(jwtUtil, times(1)).validateToken("bad-token");
        verify(chain, never()).filter(any());
    }

    @Test
    @DisplayName("Should allow valid USER token for /tatkal/book and forward X-User headers")
    void testValidUserTokenForwardsUserHeaders() {
        when(jwtUtil.validateToken("good-token")).thenReturn(true);
        when(jwtUtil.extractRole("good-token")).thenReturn("USER");
        when(jwtUtil.extractUsername("good-token")).thenReturn("ananya");
        lenient().when(chain.filter(any(ServerWebExchange.class))).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/tatkal/book")
                        .header("Authorization", "Bearer good-token")
                        .build());

        jwtFilter.filter(exchange, chain).block();

        ArgumentCaptor<ServerWebExchange> captor = ArgumentCaptor.forClass(ServerWebExchange.class);
        verify(chain, times(1)).filter(captor.capture());
        assertEquals("USER", captor.getValue().getRequest().getHeaders().getFirst("X-User-Role"));
        assertEquals("ananya", captor.getValue().getRequest().getHeaders().getFirst("X-User-Name"));
    }

    @Test
    @DisplayName("Should block USER role from admin endpoints like /user/all and /train/add")
    void testUserBlockedFromAdminPaths() {
        when(jwtUtil.validateToken("user-token")).thenReturn(true);
        when(jwtUtil.extractRole("user-token")).thenReturn("ROLE_USER");
        when(jwtUtil.extractUsername("user-token")).thenReturn("ananya");

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/user/all")
                        .header("Authorization", "Bearer user-token")
                        .build());

        jwtFilter.filter(exchange, chain).block();

        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
        verify(chain, never()).filter(any());
    }
}
