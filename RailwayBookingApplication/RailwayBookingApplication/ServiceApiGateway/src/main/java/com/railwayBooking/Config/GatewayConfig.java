package com.railwayBooking.Config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railwayBooking.Filter.JwtFilter;

@Configuration
public class GatewayConfig {

    @Autowired
    private JwtFilter jwtFilter;

    @Value("${services.user.url:http://localhost:8081}")
    private String userServiceUrl;

    @Value("${services.train.url:http://localhost:8083}")
    private String trainServiceUrl;

    @Value("${services.reservation.url:http://localhost:8084}")
    private String reservationServiceUrl;

    @Value("${services.payment.url:http://localhost:8085}")
    private String paymentServiceUrl;

    @Value("${services.tatkal.url:http://localhost:8086}")
    private String tatkalServiceUrl;

    @Bean
    public RouteLocator customRoutes(RouteLocatorBuilder builder) {

        return builder.routes()

                // USER & AUTH SWAGGER (merged into USER-SERVICE on 8081)
                .route("USER-SWAGGER",
                        r -> r.path("/user/v3/api-docs")
                              .filters(f -> f.rewritePath(
                                      "/user/v3/api-docs",
                                      "/v3/api-docs"))
                              .uri(userServiceUrl))

                .route("AUTH-SWAGGER",
                        r -> r.path("/auth/v3/api-docs")
                              .filters(f -> f.rewritePath(
                                      "/auth/v3/api-docs",
                                      "/v3/api-docs"))
                              .uri(userServiceUrl))

                // TRAIN SWAGGER
                .route("TRAIN-SWAGGER",
                        r -> r.path("/train/v3/api-docs")
                              .filters(f -> f.rewritePath(
                                      "/train/v3/api-docs",
                                      "/v3/api-docs"))
                              .uri(trainServiceUrl))

                // RESERVATION SWAGGER
                .route("RESERVATION-SWAGGER",
                        r -> r.path("/reservation/v3/api-docs")
                              .filters(f -> f.rewritePath(
                                      "/reservation/v3/api-docs",
                                      "/v3/api-docs"))
                              .uri(reservationServiceUrl))

                // PAYMENT SWAGGER
                .route("PAYMENT-SWAGGER",
                        r -> r.path("/payment/v3/api-docs")
                              .filters(f -> f.rewritePath(
                                      "/payment/v3/api-docs",
                                      "/v3/api-docs"))
                              .uri(paymentServiceUrl))

                // TATKAL SWAGGER
                .route("TATKAL-SWAGGER",
                        r -> r.path("/tatkal/v3/api-docs")
                              .filters(f -> f.rewritePath(
                                      "/tatkal/v3/api-docs",
                                      "/v3/api-docs"))
                              .uri(tatkalServiceUrl))

                // AUTH ROUTES -> USER-SERVICE (Combined Identity & User Service)
                .route("AUTH-ROUTE",
                        r -> r.path("/auth/**")
                              .filters(f -> f.dedupeResponseHeader(
                                      "Access-Control-Allow-Origin Access-Control-Allow-Credentials",
                                      "RETAIN_UNIQUE"))
                              .uri("lb://USER-SERVICE"))

                // USER SERVICE
                .route("USER-SERVICE",
                        r -> r.path("/user/**")
                              .filters(f -> f.filter(jwtFilter)
                                      .dedupeResponseHeader(
                                              "Access-Control-Allow-Origin Access-Control-Allow-Credentials",
                                              "RETAIN_UNIQUE"))
                              .uri("lb://USER-SERVICE"))

                // TRAIN SERVICE
                .route("TRAINSERVICE",
                        r -> r.path("/train/**")
                              .filters(f -> f.filter(jwtFilter)
                                      .dedupeResponseHeader(
                                              "Access-Control-Allow-Origin Access-Control-Allow-Credentials",
                                              "RETAIN_UNIQUE"))
                              .uri("lb://TRAINSERVICE"))

                // RESERVATION SERVICE
                .route("RESERVATIONSERVICE",
                        r -> r.path("/reservation/**")
                              .filters(f -> f.filter(jwtFilter)
                                      .dedupeResponseHeader(
                                              "Access-Control-Allow-Origin Access-Control-Allow-Credentials",
                                              "RETAIN_UNIQUE"))
                              .uri("lb://RESERVATIONSERVICE"))

                // PAYMENT SERVICE
                .route("PAYMENTSERVICE",
                        r -> r.path("/payment/**")
                              .filters(f -> f.filter(jwtFilter)
                                      .dedupeResponseHeader(
                                              "Access-Control-Allow-Origin Access-Control-Allow-Credentials",
                                              "RETAIN_UNIQUE"))
                              .uri("lb://PAYMENTSERVICE"))

                // TATKAL SERVICE
                .route("TATKALSERVICE",
                        r -> r.path("/tatkal/**")
                              .filters(f -> f.filter(jwtFilter)
                                      .dedupeResponseHeader(
                                              "Access-Control-Allow-Origin Access-Control-Allow-Credentials",
                                              "RETAIN_UNIQUE"))
                              .uri("lb://TATKALSERVICE"))

                .build();
    }
}
