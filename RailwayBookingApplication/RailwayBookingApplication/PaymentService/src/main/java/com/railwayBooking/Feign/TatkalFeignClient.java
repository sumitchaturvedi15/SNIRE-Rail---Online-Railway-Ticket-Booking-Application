package com.railwayBooking.Feign;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;

@FeignClient(name = "tatkal-service", url = "${services.tatkal.url:http://localhost:8086}")
public interface TatkalFeignClient {

    @PutMapping("/tatkal/confirm/{id}")
    String confirmTatkal(@PathVariable("id") Long id);
}
