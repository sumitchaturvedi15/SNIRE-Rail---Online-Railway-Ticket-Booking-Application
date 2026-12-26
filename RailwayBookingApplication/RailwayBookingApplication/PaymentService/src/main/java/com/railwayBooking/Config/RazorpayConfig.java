package com.railwayBooking.Config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.razorpay.RazorpayClient;

@Configuration
public class RazorpayConfig {

    @Value("${razorpay.key:}")
    private String key;

    @Value("${razorpay.secret:}")
    private String secret;

    @Bean
    public RazorpayClient razorpayClient() throws Exception {
        String safeKey = (key != null && !key.isBlank()) ? key.trim() : "disabled";
        String safeSecret = (secret != null && !secret.isBlank()) ? secret.trim() : "disabled";
        return new RazorpayClient(safeKey, safeSecret);
    }
}
