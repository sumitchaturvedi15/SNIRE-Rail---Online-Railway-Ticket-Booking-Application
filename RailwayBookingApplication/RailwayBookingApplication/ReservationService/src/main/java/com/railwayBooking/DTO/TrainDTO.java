package com.railwayBooking.DTO;

import java.util.List;

public class TrainDTO {

    private String trainNumber;
    private String trainName;
    private String source;
    private String destination;
    private Integer totalSeats;
    private Integer availableSeats;
    private Double fare;
    private Integer tatkalQuota;
    private Integer tatkalAvailable;
    private String departureTime;
    private String arrivalTime;
    private Integer durationMinutes;
    private Integer distanceKm;
    private String trainType;
    private String availableClasses;
    private String intermediateStations;
    private Double dynamicFare;
    private Double dynamicMultiplier;
    private String pricingTier;
    private String pricingReason;
    private List<String> routeStops;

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

    public List<String> getRouteStops() {
        return routeStops;
    }

    public void setRouteStops(List<String> routeStops) {
        this.routeStops = routeStops;
    }
}
