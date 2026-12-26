package com.railwayBooking.DTO;

public class PopularRouteDTO {

    private String source;
    private String destination;
    private int trainCount;
    private Double startingFare;
    private String sampleTrain;
    private String viaNote;

    public PopularRouteDTO() {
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

    public int getTrainCount() {
        return trainCount;
    }

    public void setTrainCount(int trainCount) {
        this.trainCount = trainCount;
    }

    public Double getStartingFare() {
        return startingFare;
    }

    public void setStartingFare(Double startingFare) {
        this.startingFare = startingFare;
    }

    public String getSampleTrain() {
        return sampleTrain;
    }

    public void setSampleTrain(String sampleTrain) {
        this.sampleTrain = sampleTrain;
    }

    public String getViaNote() {
        return viaNote;
    }

    public void setViaNote(String viaNote) {
        this.viaNote = viaNote;
    }
}
