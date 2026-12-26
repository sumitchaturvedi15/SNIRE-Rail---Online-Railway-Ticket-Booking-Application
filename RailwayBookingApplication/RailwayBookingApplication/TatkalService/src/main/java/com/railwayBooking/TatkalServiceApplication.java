package com.railwayBooking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class TatkalServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(TatkalServiceApplication.class, args);
    }
}
