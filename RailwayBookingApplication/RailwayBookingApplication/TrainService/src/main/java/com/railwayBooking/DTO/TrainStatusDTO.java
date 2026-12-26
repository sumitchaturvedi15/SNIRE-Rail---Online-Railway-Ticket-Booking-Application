package com.railwayBooking.DTO;

import java.util.List;

public class TrainStatusDTO {

    private String trainNumber;
    private String trainName;
    private String trainType;
    private String status; // ON_TIME, DELAYED, RUNNING, ARRIVED, NOT_STARTED, CANCELLED
    private int delayMinutes;
    private String currentStation;
    private String currentStationCode;
    private String nextStation;
    private String nextStationCode;
    private String source;
    private String sourceCode;
    private String destination;
    private String destinationCode;
    private String departureTime;
    private String arrivalTime;
    private int percentageComplete;
    private int platformNumber;
    private String lastUpdated;
    private String journeyDate;
    private String dataSource; // LOKO_IXIGO, LOKO_WIMT, SIMULATED, SIMULATED_FALLBACK
    private String statusNote;
    private int distanceCoveredKm;
    private int totalDistanceKm;
    private Double latitude;
    private Double longitude;
    private Integer speedKmph;
    private Double distanceFromCurrentStationKm;
    private List<StationStopDTO> stops;

    public TrainStatusDTO() {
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

    public String getTrainType() {
        return trainType;
    }

    public void setTrainType(String trainType) {
        this.trainType = trainType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public int getDelayMinutes() {
        return delayMinutes;
    }

    public void setDelayMinutes(int delayMinutes) {
        this.delayMinutes = delayMinutes;
    }

    public String getCurrentStation() {
        return currentStation;
    }

    public void setCurrentStation(String currentStation) {
        this.currentStation = currentStation;
    }

    public String getNextStation() {
        return nextStation;
    }

    public void setNextStation(String nextStation) {
        this.nextStation = nextStation;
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

    public int getPercentageComplete() {
        return percentageComplete;
    }

    public void setPercentageComplete(int percentageComplete) {
        this.percentageComplete = percentageComplete;
    }

    public int getPlatformNumber() {
        return platformNumber;
    }

    public void setPlatformNumber(int platformNumber) {
        this.platformNumber = platformNumber;
    }

    public String getLastUpdated() {
        return lastUpdated;
    }

    public void setLastUpdated(String lastUpdated) {
        this.lastUpdated = lastUpdated;
    }

    public List<StationStopDTO> getStops() {
        return stops;
    }

    public void setStops(List<StationStopDTO> stops) {
        this.stops = stops;
    }

    public String getCurrentStationCode() {
        return currentStationCode;
    }

    public void setCurrentStationCode(String currentStationCode) {
        this.currentStationCode = currentStationCode;
    }

    public String getNextStationCode() {
        return nextStationCode;
    }

    public void setNextStationCode(String nextStationCode) {
        this.nextStationCode = nextStationCode;
    }

    public String getSourceCode() {
        return sourceCode;
    }

    public void setSourceCode(String sourceCode) {
        this.sourceCode = sourceCode;
    }

    public String getDestinationCode() {
        return destinationCode;
    }

    public void setDestinationCode(String destinationCode) {
        this.destinationCode = destinationCode;
    }

    public String getJourneyDate() {
        return journeyDate;
    }

    public void setJourneyDate(String journeyDate) {
        this.journeyDate = journeyDate;
    }

    public String getDataSource() {
        return dataSource;
    }

    public void setDataSource(String dataSource) {
        this.dataSource = dataSource;
    }

    public String getStatusNote() {
        return statusNote;
    }

    public void setStatusNote(String statusNote) {
        this.statusNote = statusNote;
    }

    public int getDistanceCoveredKm() {
        return distanceCoveredKm;
    }

    public void setDistanceCoveredKm(int distanceCoveredKm) {
        this.distanceCoveredKm = distanceCoveredKm;
    }

    public int getTotalDistanceKm() {
        return totalDistanceKm;
    }

    public void setTotalDistanceKm(int totalDistanceKm) {
        this.totalDistanceKm = totalDistanceKm;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public Integer getSpeedKmph() {
        return speedKmph;
    }

    public void setSpeedKmph(Integer speedKmph) {
        this.speedKmph = speedKmph;
    }

    public Double getDistanceFromCurrentStationKm() {
        return distanceFromCurrentStationKm;
    }

    public void setDistanceFromCurrentStationKm(Double distanceFromCurrentStationKm) {
        this.distanceFromCurrentStationKm = distanceFromCurrentStationKm;
    }
}
