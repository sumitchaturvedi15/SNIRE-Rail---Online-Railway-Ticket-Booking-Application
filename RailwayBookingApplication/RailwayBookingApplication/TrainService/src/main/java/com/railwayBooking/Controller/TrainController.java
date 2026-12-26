package com.railwayBooking.Controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import com.railwayBooking.DTO.DynamicFareQuoteDTO;
import com.railwayBooking.DTO.PopularRouteDTO;
import com.railwayBooking.DTO.StationSuggestionDTO;
import com.railwayBooking.DTO.TrainStatusDTO;
import com.railwayBooking.Entity.Train;
import com.railwayBooking.Messaging.RailwayEvent;
import com.railwayBooking.Service.TrainService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/train")
public class TrainController {

    @Autowired
    private TrainService trainService;

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/add")
    public Train addTrain(@Valid @RequestBody Train train) {
        return trainService.addTrain(train);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/seed-demo")
    public List<Train> seedDemoTrains() {
        return trainService.seedDemoFleet();
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/all")
    public List<Train> getAllTrains() {
        return trainService.getAllTrains();
    }

    @GetMapping("/number/{trainNumber}")
    public Train getTrain(@PathVariable("trainNumber") String trainNumber) {
        return trainService.getTrainByNumber(trainNumber);
    }

    public List<Train> searchTrain(String source, String destination) {
        return trainService.searchTrain(source, destination);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/search")
    public List<Train> searchTrain(
            @RequestParam(value = "source", required = false, defaultValue = "") String source,
            @RequestParam(value = "destination", required = false, defaultValue = "") String destination,
            @RequestParam(value = "journeyDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journeyDate) {
        if (journeyDate != null) {
            return trainService.searchTrain(source, destination, journeyDate);
        }
        return trainService.searchTrain(source, destination);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/stations")
    public List<StationSuggestionDTO> getStationSuggestions(
            @RequestParam(value = "q", required = false, defaultValue = "") String query,
            @RequestParam(value = "from", required = false, defaultValue = "") String fromStation) {
        return trainService.getStationSuggestions(query, fromStation);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/popular-routes")
    public List<PopularRouteDTO> getPopularRoutes() {
        return trainService.getPopularRoutes();
    }

    @GetMapping("/quote")
    public DynamicFareQuoteDTO getDynamicFareQuote(
            @RequestParam("trainNumber") String trainNumber,
            @RequestParam(value = "source", required = false, defaultValue = "") String source,
            @RequestParam(value = "destination", required = false, defaultValue = "") String destination,
            @RequestParam(value = "coachClass", required = false, defaultValue = "SL") String coachClass,
            @RequestParam(value = "journeyDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate journeyDate,
            @RequestParam(value = "tatkal", required = false, defaultValue = "false") boolean isTatkal) {
        return trainService.getFareQuote(trainNumber, source, destination, coachClass, journeyDate, isTatkal);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/events")
    public List<RailwayEvent> getRecentEvents() {
        return trainService.getRecentMessagingEvents();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/messaging-status")
    public Map<String, Object> getMessagingStatus() {
        return trainService.getMessagingStatus();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/update/{trainNumber}")
    public Train updateTrain(@PathVariable("trainNumber") String trainNumber, @Valid @RequestBody Train train) {
        return trainService.updateTrain(trainNumber, train);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/delete/{trainNumber}")
    public String deleteTrain(@PathVariable("trainNumber") String trainNumber) {
        trainService.deleteTrain(trainNumber);
        return "Train deleted successfully";
    }

    @GetMapping("/role")
    public String role() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            return "Authentication is NULL";
        }
        return authentication.getAuthorities().toString();
    }

    @PutMapping("/decrease-seat/{trainNumber}")
    public Train decreaseSeat(
            @PathVariable("trainNumber") String trainNumber,
            @RequestParam(value = "count", defaultValue = "1") int count) {
        return trainService.decreaseSeat(trainNumber, count);
    }

    @PutMapping("/increase-seat/{trainNumber}")
    public Train increaseSeat(
            @PathVariable("trainNumber") String trainNumber,
            @RequestParam(value = "count", defaultValue = "1") int count) {
        return trainService.increaseSeat(trainNumber, count);
    }

    @PutMapping("/decrease-tatkal/{trainNumber}")
    public Train decreaseTatkalSeat(
            @PathVariable("trainNumber") String trainNumber,
            @RequestParam(value = "count", defaultValue = "1") int count) {
        return trainService.decreaseTatkalSeat(trainNumber, count);
    }

    @PutMapping("/increase-tatkal/{trainNumber}")
    public Train increaseTatkalSeat(
            @PathVariable("trainNumber") String trainNumber,
            @RequestParam(value = "count", defaultValue = "1") int count) {
        return trainService.increaseTatkalSeat(trainNumber, count);
    }

    public TrainStatusDTO getTrainStatus(String trainNumber) {
        return trainService.getLiveStatus(trainNumber);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/status/{trainNumber}")
    public TrainStatusDTO getTrainStatus(
            @PathVariable("trainNumber") String trainNumber,
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return trainService.getLiveStatus(trainNumber, date);
    }

    @PreAuthorize("hasAnyRole('ADMIN','USER')")
    @GetMapping("/classes/{trainNumber}")
    public String[] getAvailableClasses(@PathVariable("trainNumber") String trainNumber) {
        Train train = trainService.getTrainByNumber(trainNumber);
        String classes = train.getAvailableClasses();
        return (classes != null && !classes.isBlank())
                ? classes.split("\\s*,\\s*")
                : new String[] { "SL", "3A", "2A", "1A", "CC" };
    }
}
