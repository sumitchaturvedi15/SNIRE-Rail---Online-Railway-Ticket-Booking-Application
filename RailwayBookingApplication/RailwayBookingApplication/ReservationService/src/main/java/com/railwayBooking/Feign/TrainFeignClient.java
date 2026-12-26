package com.railwayBooking.Feign;

import java.time.LocalDate;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.railwayBooking.DTO.DynamicFareQuoteDTO;
import com.railwayBooking.DTO.TrainDTO;

@FeignClient(
        name = "train-service",
        url = "${services.train.url:http://localhost:8083}"
)
public interface TrainFeignClient {

    @GetMapping("/train/number/{trainNumber}")
    TrainDTO getTrainByNumber(
            @PathVariable("trainNumber") String trainNumber);

    @GetMapping("/train/quote")
    DynamicFareQuoteDTO getFareQuote(
            @RequestParam("trainNumber") String trainNumber,
            @RequestParam(value = "source", required = false, defaultValue = "") String source,
            @RequestParam(value = "destination", required = false, defaultValue = "") String destination,
            @RequestParam(value = "coachClass", required = false, defaultValue = "SL") String coachClass,
            @RequestParam(value = "journeyDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journeyDate,
            @RequestParam(value = "tatkal", required = false, defaultValue = "false") boolean isTatkal);

    @PutMapping("/train/decrease-seat/{trainNumber}")
    TrainDTO decreaseSeat(
            @PathVariable("trainNumber") String trainNumber,
            @RequestParam(value = "count", defaultValue = "1") int count);

    @PutMapping("/train/increase-seat/{trainNumber}")
    TrainDTO increaseSeat(
            @PathVariable("trainNumber") String trainNumber,
            @RequestParam(value = "count", defaultValue = "1") int count);
}
