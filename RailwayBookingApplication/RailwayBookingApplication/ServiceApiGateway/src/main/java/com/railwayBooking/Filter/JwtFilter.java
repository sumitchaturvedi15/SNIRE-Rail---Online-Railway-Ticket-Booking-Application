package com.railwayBooking.Filter;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;

import com.railwayBooking.Util.JwtUtil;

import reactor.core.publisher.Mono;

@Component
public class JwtFilter implements GatewayFilter {

	@Autowired
	private JwtUtil jwtUtil;

	@Override
	public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
		if (exchange.getRequest().getMethod() == HttpMethod.OPTIONS) {
			return chain.filter(exchange);
		}

		String path = exchange.getRequest().getURI().getPath();

		// 1. Allow public endpoints without token
		if (isPublicPath(path)) {
			return chain.filter(exchange);
		}

		// 2. Validate Authorization header
		String authHeader = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
		if (authHeader == null || !authHeader.trim().toLowerCase().startsWith("bearer")) {
			return writeError(exchange, HttpStatus.UNAUTHORIZED, "Missing or invalid Authorization header");
		}

		String token = authHeader.trim();
		while (token.toLowerCase().startsWith("bearer")) {
			token = token.substring(6).trim();
		}

		if (token.isBlank() || !jwtUtil.validateToken(token)) {
			return writeError(exchange, HttpStatus.UNAUTHORIZED, "Invalid or expired JWT token");
		}

		// 3. Extract identity from token
		String rawRole = jwtUtil.extractRole(token);
		String role = normalizeRole(rawRole);
		String username = jwtUtil.extractUsername(token);

		// 4. Coarse-grained Role Authorization at Gateway
		if (!isAuthorized(path, role)) {
			return writeError(exchange, HttpStatus.FORBIDDEN, "Access Denied: insufficient permissions");
		}

		// 5. Forward request with user context headers
		return chain.filter(
				exchange.mutate().request(
						exchange.getRequest().mutate()
								.header("X-User-Role", role)
								.header("X-User-Name", username != null ? username : "")
								.build()
				).build()
		);
	}

	private Mono<Void> writeError(ServerWebExchange exchange, HttpStatus status, String message) {
		exchange.getResponse().setStatusCode(status);
		exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
		String json = String.format(
				"{\"status\":%d,\"error\":\"%s\",\"message\":\"%s\"}",
				status.value(),
				status.getReasonPhrase(),
				message.replace("\"", "\\\""));
		DataBuffer buffer = exchange.getResponse().bufferFactory()
				.wrap(json.getBytes(StandardCharsets.UTF_8));
		return exchange.getResponse().writeWith(Mono.just(buffer));
	}

	private boolean isPublicPath(String path) {
		return path.contains("/swagger-ui")
				|| path.contains("/v3/api-docs")
				|| path.startsWith("/auth/")
				|| path.equals("/user/register")
				|| path.startsWith("/tatkal/window-status");
	}

	private String normalizeRole(String rawRole) {
		if (rawRole == null || rawRole.isBlank()) {
			return "USER";
		}
		String role = rawRole.trim().toUpperCase();
		if (role.startsWith("ROLE_")) {
			role = role.substring(5);
		}
		return role;
	}

	private boolean isAuthorized(String path, String role) {
		boolean isAdmin = "ADMIN".equalsIgnoreCase(role);
		boolean isUser = "USER".equalsIgnoreCase(role);

		// ADMIN-only endpoints
		if (path.startsWith("/train/add")
				|| path.startsWith("/train/update")
				|| path.startsWith("/train/delete")
				|| path.startsWith("/train/seed-demo")
				|| path.startsWith("/train/events")
				|| path.startsWith("/train/messaging-status")
				|| path.startsWith("/payment/all")
				|| path.startsWith("/user/all")) {
			return isAdmin;
		}

		// Endpoints accessible to both USER and ADMIN
		if (path.startsWith("/train/all")
				|| path.startsWith("/train/search")
				|| path.startsWith("/train/stations")
				|| path.startsWith("/train/popular-routes")
				|| path.startsWith("/train/quote")
				|| path.startsWith("/train/number")
				|| path.startsWith("/train/status")
				|| path.startsWith("/train/classes")
				|| path.startsWith("/reservation")
				|| path.startsWith("/tatkal")
				|| path.startsWith("/payment")
				|| path.startsWith("/user")) {
			return isAdmin || isUser;
		}

		return isAdmin || isUser;
	}
}
