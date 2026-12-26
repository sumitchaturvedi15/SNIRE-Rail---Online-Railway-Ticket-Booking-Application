package com.railwayBooking.DTO;

import java.util.ArrayList;
import java.util.List;

public class StationSuggestionDTO {

    private String stationName;
    private String stationCode;
    private String displayName;
    private int trainCount;
    private List<String> sampleTrains = new ArrayList<>();
    private List<String> connectedStations = new ArrayList<>();

    public StationSuggestionDTO() {
    }

    public String getStationName() {
        return stationName;
    }

    public void setStationName(String stationName) {
        this.stationName = stationName;
    }

    public String getStationCode() {
        return stationCode;
    }

    public void setStationCode(String stationCode) {
        this.stationCode = stationCode;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public int getTrainCount() {
        return trainCount;
    }

    public void setTrainCount(int trainCount) {
        this.trainCount = trainCount;
    }

    public List<String> getSampleTrains() {
        return sampleTrains;
    }

    public void setSampleTrains(List<String> sampleTrains) {
        this.sampleTrains = sampleTrains;
    }

    public List<String> getConnectedStations() {
        return connectedStations;
    }

    public void setConnectedStations(List<String> connectedStations) {
        this.connectedStations = connectedStations;
    }
}
