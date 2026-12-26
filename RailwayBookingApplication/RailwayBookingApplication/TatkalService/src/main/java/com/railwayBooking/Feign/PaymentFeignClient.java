package com.railwayBooking.Feign;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import com.railwayBooking.DTO.PaymentRequest;

@FeignClient(name = "payment-service", url = "${services.payment.url:http://localhost:8085}")
public interface PaymentFeignClient {

    @PostMapping("/payment/create-order")
    String createOrder(@RequestBody PaymentRequest request);
}
