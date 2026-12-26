package com.railwayBooking.DTO;

public class StationStopDTO {

    private String stationName;
    private String stationCode;
    private String scheduledTime;
    private String estimatedTime;
    private String scheduledDeparture;
    private String estimatedDeparture;
    private int distanceKm;
    private int platformNumber;
    private int delayMinutes;
    private int haltMinutes;
    private boolean stoppingStation = true;
    private boolean cancelled;
    private boolean diverted;
    private String stopStatus; // PASSED, CURRENT, UPCOMING

    public StationStopDTO() {
    }

    public StationStopDTO(
            String stationName,
            String scheduledTime,
            String estimatedTime,
            int distanceKm,
            int platformNumber,
            String stopStatus) {
        this.stationName = stationName;
        this.scheduledTime = scheduledTime;
        this.estimatedTime = estimatedTime;
        this.distanceKm = distanceKm;
        this.platformNumber = platformNumber;
        this.stopStatus = stopStatus;
    }

    public String getStationName() {
        return stationName;
    }

    public void setStationName(String stationName) {
        this.stationName = stationName;
    }

    public String getScheduledTime() {
        return scheduledTime;
    }

    public void setScheduledTime(String scheduledTime) {
        this.scheduledTime = scheduledTime;
    }

    public String getEstimatedTime() {
        return estimatedTime;
    }

    public void setEstimatedTime(String estimatedTime) {
        this.estimatedTime = estimatedTime;
    }

    public int getDistanceKm() {
        return distanceKm;
    }

    public void setDistanceKm(int distanceKm) {
        this.distanceKm = distanceKm;
    }

    public int getPlatformNumber() {
        return platformNumber;
    }

    public void setPlatformNumber(int platformNumber) {
        this.platformNumber = platformNumber;
    }

    public String getStopStatus() {
        return stopStatus;
    }

    public void setStopStatus(String stopStatus) {
        this.stopStatus = stopStatus;
    }

    public String getStationCode() {
        return stationCode;
    }

    public void setStationCode(String stationCode) {
        this.stationCode = stationCode;
    }

    public String getScheduledDeparture() {
        return scheduledDeparture;
    }

    public void setScheduledDeparture(String scheduledDeparture) {
        this.scheduledDeparture = scheduledDeparture;
    }

    public String getEstimatedDeparture() {
        return estimatedDeparture;
    }

    public void setEstimatedDeparture(String estimatedDeparture) {
        this.estimatedDeparture = estimatedDeparture;
    }

    public int getDelayMinutes() {
        return delayMinutes;
    }

    public void setDelayMinutes(int delayMinutes) {
        this.delayMinutes = delayMinutes;
    }

    public int getHaltMinutes() {
        return haltMinutes;
    }

    public void setHaltMinutes(int haltMinutes) {
        this.haltMinutes = haltMinutes;
    }

    public boolean isStoppingStation() {
        return stoppingStation;
    }

    public void setStoppingStation(boolean stoppingStation) {
        this.stoppingStation = stoppingStation;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    public boolean isDiverted() {
        return diverted;
    }

    public void setDiverted(boolean diverted) {
        this.diverted = diverted;
    }
}
