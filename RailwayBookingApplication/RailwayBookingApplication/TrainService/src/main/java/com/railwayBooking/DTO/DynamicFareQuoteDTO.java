package com.railwayBooking.DTO;

public class DynamicFareQuoteDTO {

    private String trainNumber;
    private String trainName;
    private String boardingStation;
    private String destinationStation;
    private String coachClass;
    private String journeyDate;
    private boolean tatkal;
    private int segmentDistanceKm;
    private int fullDistanceKm;
    private int segmentDurationMinutes;
    private String segmentDepartureTime;
    private String segmentArrivalTime;
    private double segmentFraction;
    private double fullRouteBaseFare;
    private double segmentBaseFare;
    private double dynamicMultiplier;
    private int occupancyPercent;
    private int recentDemandCount;
    private String pricingTier;
    private String pricingReason;
    private double dynamicSlUnitFare;
    private double classMultiplier;
    private double classUnitFare;
    private double tatkalSurchargePerSeat;
    private double gstPerSeat;
    private double convenienceFee;
    private double perSeatEstimatedTotal;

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

    public String getBoardingStation() {
        return boardingStation;
    }

    public void setBoardingStation(String boardingStation) {
        this.boardingStation = boardingStation;
    }

    public String getDestinationStation() {
        return destinationStation;
    }

    public void setDestinationStation(String destinationStation) {
        this.destinationStation = destinationStation;
    }

    public String getCoachClass() {
        return coachClass;
    }

    public void setCoachClass(String coachClass) {
        this.coachClass = coachClass;
    }

    public String getJourneyDate() {
        return journeyDate;
    }

    public void setJourneyDate(String journeyDate) {
        this.journeyDate = journeyDate;
    }

    public boolean isTatkal() {
        return tatkal;
    }

    public void setTatkal(boolean tatkal) {
        this.tatkal = tatkal;
    }

    public int getSegmentDistanceKm() {
        return segmentDistanceKm;
    }

    public void setSegmentDistanceKm(int segmentDistanceKm) {
        this.segmentDistanceKm = segmentDistanceKm;
    }

    public int getFullDistanceKm() {
        return fullDistanceKm;
    }

    public void setFullDistanceKm(int fullDistanceKm) {
        this.fullDistanceKm = fullDistanceKm;
    }

    public int getSegmentDurationMinutes() {
        return segmentDurationMinutes;
    }

    public void setSegmentDurationMinutes(int segmentDurationMinutes) {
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

    public double getSegmentFraction() {
        return segmentFraction;
    }

    public void setSegmentFraction(double segmentFraction) {
        this.segmentFraction = segmentFraction;
    }

    public double getFullRouteBaseFare() {
        return fullRouteBaseFare;
    }

    public void setFullRouteBaseFare(double fullRouteBaseFare) {
        this.fullRouteBaseFare = fullRouteBaseFare;
    }

    public double getSegmentBaseFare() {
        return segmentBaseFare;
    }

    public void setSegmentBaseFare(double segmentBaseFare) {
        this.segmentBaseFare = segmentBaseFare;
    }

    public double getDynamicMultiplier() {
        return dynamicMultiplier;
    }

    public void setDynamicMultiplier(double dynamicMultiplier) {
        this.dynamicMultiplier = dynamicMultiplier;
    }

    public int getOccupancyPercent() {
        return occupancyPercent;
    }

    public void setOccupancyPercent(int occupancyPercent) {
        this.occupancyPercent = occupancyPercent;
    }

    public int getRecentDemandCount() {
        return recentDemandCount;
    }

    public void setRecentDemandCount(int recentDemandCount) {
        this.recentDemandCount = recentDemandCount;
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

    public double getDynamicSlUnitFare() {
        return dynamicSlUnitFare;
    }

    public void setDynamicSlUnitFare(double dynamicSlUnitFare) {
        this.dynamicSlUnitFare = dynamicSlUnitFare;
    }

    public double getClassMultiplier() {
        return classMultiplier;
    }

    public void setClassMultiplier(double classMultiplier) {
        this.classMultiplier = classMultiplier;
    }

    public double getClassUnitFare() {
        return classUnitFare;
    }

    public void setClassUnitFare(double classUnitFare) {
        this.classUnitFare = classUnitFare;
    }

    public double getTatkalSurchargePerSeat() {
        return tatkalSurchargePerSeat;
    }

    public void setTatkalSurchargePerSeat(double tatkalSurchargePerSeat) {
        this.tatkalSurchargePerSeat = tatkalSurchargePerSeat;
    }

    public double getGstPerSeat() {
        return gstPerSeat;
    }

    public void setGstPerSeat(double gstPerSeat) {
        this.gstPerSeat = gstPerSeat;
    }

    public double getConvenienceFee() {
        return convenienceFee;
    }

    public void setConvenienceFee(double convenienceFee) {
        this.convenienceFee = convenienceFee;
    }

    public double getPerSeatEstimatedTotal() {
        return perSeatEstimatedTotal;
    }

    public void setPerSeatEstimatedTotal(double perSeatEstimatedTotal) {
        this.perSeatEstimatedTotal = perSeatEstimatedTotal;
    }
}
