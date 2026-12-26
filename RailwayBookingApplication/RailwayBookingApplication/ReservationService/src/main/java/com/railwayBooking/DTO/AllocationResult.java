package com.railwayBooking.DTO;

public class AllocationResult {

    private String coachNumber;
    private String berthNumber;
    private String berthType;

    public AllocationResult() {
    }

    public AllocationResult(String coachNumber, String berthNumber, String berthType) {
        this.coachNumber = coachNumber;
        this.berthNumber = berthNumber;
        this.berthType = berthType;
    }

    public String getCoachNumber() {
        return coachNumber;
    }

    public void setCoachNumber(String coachNumber) {
        this.coachNumber = coachNumber;
    }

    public String getBerthNumber() {
        return berthNumber;
    }

    public void setBerthNumber(String berthNumber) {
        this.berthNumber = berthNumber;
    }

    public String getBerthType() {
        return berthType;
    }

    public void setBerthType(String berthType) {
        this.berthType = berthType;
    }

    public String key() {
        return coachNumber + "-" + berthNumber;
    }
}
