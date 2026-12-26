package com.railwayBooking.DTO;

public class BerthSlotDTO {

    private String coachNumber;
    private int berthNumber;
    private String berthType;
    private int bayNumber;
    private boolean occupied;
    private boolean seniorFriendly;

    public BerthSlotDTO() {
    }

    public BerthSlotDTO(
            String coachNumber,
            int berthNumber,
            String berthType,
            int bayNumber,
            boolean occupied,
            boolean seniorFriendly) {
        this.coachNumber = coachNumber;
        this.berthNumber = berthNumber;
        this.berthType = berthType;
        this.bayNumber = bayNumber;
        this.occupied = occupied;
        this.seniorFriendly = seniorFriendly;
    }

    public String getCoachNumber() {
        return coachNumber;
    }

    public void setCoachNumber(String coachNumber) {
        this.coachNumber = coachNumber;
    }

    public int getBerthNumber() {
        return berthNumber;
    }

    public void setBerthNumber(int berthNumber) {
        this.berthNumber = berthNumber;
    }

    public String getBerthType() {
        return berthType;
    }

    public void setBerthType(String berthType) {
        this.berthType = berthType;
    }

    public int getBayNumber() {
        return bayNumber;
    }

    public void setBayNumber(int bayNumber) {
        this.bayNumber = bayNumber;
    }

    public boolean isOccupied() {
        return occupied;
    }

    public void setOccupied(boolean occupied) {
        this.occupied = occupied;
    }

    public boolean isSeniorFriendly() {
        return seniorFriendly;
    }

    public void setSeniorFriendly(boolean seniorFriendly) {
        this.seniorFriendly = seniorFriendly;
    }
}
