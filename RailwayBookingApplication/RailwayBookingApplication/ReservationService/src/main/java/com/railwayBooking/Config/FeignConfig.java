package com.railwayBooking.Config;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor requestInterceptor() {
        return new RequestInterceptor() {
            @Override
            public void apply(RequestTemplate template) {
                ServletRequestAttributes attributes =
                        (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
                if (attributes != null) {
                    HttpServletRequest request = attributes.getRequest();
                    String authHeader = request.getHeader("Authorization");
                    if (authHeader != null && !authHeader.isBlank()) {
                        template.header("Authorization", authHeader);
                    }
                    String roleHeader = request.getHeader("X-User-Role");
                    if (roleHeader != null && !roleHeader.isBlank()) {
                        template.header("X-User-Role", roleHeader);
                    }
                    String userHeader = request.getHeader("X-User-Name");
                    if (userHeader != null && !userHeader.isBlank()) {
                        template.header("X-User-Name", userHeader);
                    }
                }
            }
        };
    }
}
