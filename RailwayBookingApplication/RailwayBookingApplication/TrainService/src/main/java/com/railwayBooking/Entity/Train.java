package com.railwayBooking.Entity;

import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Transient;
import jakarta.validation.constraints.*;

@Entity
public class Train {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long trainId;

    @NotBlank(message = "Train number cannot be empty")
    @Size(max = 10, message = "Train number cannot exceed 10 characters")
    @Column(unique = true, nullable = false)
    private String trainNumber;

    @NotBlank(message = "Train name cannot be empty")
    @Size(max = 80, message = "Train name cannot exceed 80 characters")
    @Column(nullable = false, length = 80)
    private String trainName;

    @NotBlank(message = "Source cannot be empty")
    @Size(max = 60, message = "Source cannot exceed 60 characters")
    @Column(nullable = false, length = 60)
    private String source;

    @NotBlank(message = "Destination cannot be empty")
    @Size(max = 60, message = "Destination cannot exceed 60 characters")
    @Column(nullable = false, length = 60)
    private String destination;

    @Min(value = 1, message = "Total seats must be greater than 0")
    @Max(value = 5000, message = "Total seats cannot exceed 5000")
    @Column(nullable = false)
    private Integer totalSeats;

    @Min(value = 0, message = "Available seats cannot be negative")
    @Max(value = 5000, message = "Available seats cannot exceed 5000")
    @Column(nullable = false)
    private Integer availableSeats;

    @Min(value = 1, message = "Fare must be greater than 0")
    @Max(value = 50000, message = "Fare cannot exceed 50000")
    @Column(nullable = false)
    private Double fare;

    @Min(value = 0, message = "Tatkal quota cannot be negative")
    @Column(nullable = false, columnDefinition = "INT DEFAULT 0")
    private Integer tatkalQuota = 0;

    @Min(value = 0, message = "Tatkal available cannot be negative")
    @Column(nullable = false, columnDefinition = "INT DEFAULT 0")
    private Integer tatkalAvailable = 0;

    @Size(max = 5, message = "Departure time must be HH:mm")
    @Column(nullable = false, columnDefinition = "VARCHAR(5) DEFAULT '08:00'")
    private String departureTime = "08:00";

    @Size(max = 5, message = "Arrival time must be HH:mm")
    @Column(nullable = false, columnDefinition = "VARCHAR(5) DEFAULT '16:30'")
    private String arrivalTime = "16:30";

    @Min(value = 0)
    @Column(nullable = false, columnDefinition = "INT DEFAULT 510")
    private Integer durationMinutes = 510;

    @Min(value = 0)
    @Column(nullable = false, columnDefinition = "INT DEFAULT 450")
    private Integer distanceKm = 450;

    @Size(max = 20)
    @Column(nullable = false, columnDefinition = "VARCHAR(20) DEFAULT 'EXPRESS'")
    private String trainType = "EXPRESS";

    @Size(max = 50)
    @Column(nullable = false, columnDefinition = "VARCHAR(50) DEFAULT 'DAILY'")
    private String runsOnDays = "DAILY";

    @Size(max = 30)
    @Column(nullable = false, columnDefinition = "VARCHAR(30) DEFAULT 'SL,3A,2A,1A,CC'")
    private String availableClasses = "SL,3A,2A,1A,CC";

    @Size(max = 1000)
    @Column(length = 1000)
    private String intermediateStations;

    @Transient
    private String matchedSource;

    @Transient
    private String matchedDestination;

    @Transient
    private Integer segmentDistanceKm;

    @Transient
    private Integer segmentDurationMinutes;

    @Transient
    private String segmentDepartureTime;

    @Transient
    private String segmentArrivalTime;

    @Transient
    private Double baseSegmentFare;

    @Transient
    private Double dynamicFare;

    @Transient
    private Double dynamicMultiplier;

    @Transient
    private String pricingTier;

    @Transient
    private String pricingReason;

    @Transient
    private Integer occupancyPercent;

    @Transient
    private List<String> routeStops;

    public Train() {
    }

    public Long getTrainId() {
        return trainId;
    }

    public void setTrainId(Long trainId) {
        this.trainId = trainId;
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public void setTrainNumber(String trainNumber) {
        this.trainNumber = trainNumber;
    }

    public String getTrainName() {
        return trainName;
    }

    public void setTrainName(String trainName) {
        this.trainName = trainName;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public Integer getTotalSeats() {
        return totalSeats;
    }

    public void setTotalSeats(Integer totalSeats) {
        this.totalSeats = totalSeats;
    }

    public Integer getAvailableSeats() {
        return availableSeats;
    }

    public void setAvailableSeats(Integer availableSeats) {
        this.availableSeats = availableSeats;
    }

    public Double getFare() {
        return fare;
    }

    public void setFare(Double fare) {
        this.fare = fare;
    }

    public Integer getTatkalQuota() {
        return tatkalQuota;
    }

    public void setTatkalQuota(Integer tatkalQuota) {
        this.tatkalQuota = tatkalQuota;
    }

    public Integer getTatkalAvailable() {
        return tatkalAvailable;
    }

    public void setTatkalAvailable(Integer tatkalAvailable) {
        this.tatkalAvailable = tatkalAvailable;
    }

    public String getDepartureTime() {
        return departureTime;
    }

    public void setDepartureTime(String departureTime) {
        this.departureTime = departureTime;
    }

    public String getArrivalTime() {
        return arrivalTime;
    }

    public void setArrivalTime(String arrivalTime) {
        this.arrivalTime = arrivalTime;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(Integer durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public Integer getDistanceKm() {
        return distanceKm;
    }

    public void setDistanceKm(Integer distanceKm) {
        this.distanceKm = distanceKm;
    }

    public String getTrainType() {
        return trainType;
    }

    public void setTrainType(String trainType) {
        this.trainType = trainType;
    }

    public String getRunsOnDays() {
        return runsOnDays;
    }

    public void setRunsOnDays(String runsOnDays) {
        this.runsOnDays = runsOnDays;
    }

    public String getAvailableClasses() {
        return availableClasses;
    }

    public void setAvailableClasses(String availableClasses) {
        this.availableClasses = availableClasses;
    }

    public String getIntermediateStations() {
        return intermediateStations;
    }

    public void setIntermediateStations(String intermediateStations) {
        this.intermediateStations = intermediateStations;
    }

    public String getMatchedSource() {
        return matchedSource;
    }

    public void setMatchedSource(String matchedSource) {
        this.matchedSource = matchedSource;
    }

    public String getMatchedDestination() {
        return matchedDestination;
    }

    public void setMatchedDestination(String matchedDestination) {
        this.matchedDestination = matchedDestination;
    }

    public Integer getSegmentDistanceKm() {
        return segmentDistanceKm;
    }

    public void setSegmentDistanceKm(Integer segmentDistanceKm) {
        this.segmentDistanceKm = segmentDistanceKm;
    }

    public Integer getSegmentDurationMinutes() {
        return segmentDurationMinutes;
    }

    public void setSegmentDurationMinutes(Integer segmentDurationMinutes) {
        this.segmentDurationMinutes = segmentDurationMinutes;
    }

    public String getSegmentDepartureTime() {
        return segmentDepartureTime;
    }

    public void setSegmentDepartureTime(String segmentDepartureTime) {
        this.segmentDepartureTime = segmentDepartureTime;
    }

    public String getSegmentArrivalTime() {
        return segmentArrivalTime;
    }

    public void setSegmentArrivalTime(String segmentArrivalTime) {
        this.segmentArrivalTime = segmentArrivalTime;
    }

    public Double getBaseSegmentFare() {
        return baseSegmentFare;
    }

    public void setBaseSegmentFare(Double baseSegmentFare) {
        this.baseSegmentFare = baseSegmentFare;
    }

    public Double getDynamicFare() {
        return dynamicFare;
    }

    public void setDynamicFare(Double dynamicFare) {
        this.dynamicFare = dynamicFare;
    }

    public Double getDynamicMultiplier() {
        return dynamicMultiplier;
    }

    public void setDynamicMultiplier(Double dynamicMultiplier) {
        this.dynamicMultiplier = dynamicMultiplier;
    }

    public String getPricingTier() {
        return pricingTier;
    }

    public void setPricingTier(String pricingTier) {
        this.pricingTier = pricingTier;
    }

    public String getPricingReason() {
        return pricingReason;
    }

    public void setPricingReason(String pricingReason) {
        this.pricingReason = pricingReason;
    }

    public Integer getOccupancyPercent() {
        return occupancyPercent;
    }

    public void setOccupancyPercent(Integer occupancyPercent) {
        this.occupancyPercent = occupancyPercent;
    }

    public List<String> getRouteStops() {
        return routeStops;
    }

    public void setRouteStops(List<String> routeStops) {
        this.routeStops = routeStops;
    }
}
