package com.railwayBooking.DTO;

import java.util.List;

public class CoachMapDTO {

    private String trainNumber;
    private String journeyDate;
    private String coachClass;
    private String coachPrefix;
    private int berthsPerCoach;
    private int baySize;
    private List<String> coachNumbers;
    private List<BerthSlotDTO> berths;
    private int occupiedCount;
    private int totalCapacity;

    public CoachMapDTO() {
    }

    public String getTrainNumber() {
        return trainNumber;
    }

    public void setTrainNumber(String trainNumber) {
        this.trainNumber = trainNumber;
    }

    public String getJourneyDate() {
        return journeyDate;
    }

    public void setJourneyDate(String journeyDate) {
        this.journeyDate = journeyDate;
    }

    public String getCoachClass() {
        return coachClass;
    }

    public void setCoachClass(String coachClass) {
        this.coachClass = coachClass;
    }

    public String getCoachPrefix() {
        return coachPrefix;
    }

    public void setCoachPrefix(String coachPrefix) {
        this.coachPrefix = coachPrefix;
    }

    public int getBerthsPerCoach() {
        return berthsPerCoach;
    }

    public void setBerthsPerCoach(int berthsPerCoach) {
        this.berthsPerCoach = berthsPerCoach;
    }

    public int getBaySize() {
        return baySize;
    }

    public void setBaySize(int baySize) {
        this.baySize = baySize;
    }

    public List<String> getCoachNumbers() {
        return coachNumbers;
    }

    public void setCoachNumbers(List<String> coachNumbers) {
        this.coachNumbers = coachNumbers;
    }

    public List<BerthSlotDTO> getBerths() {
        return berths;
    }

    public void setBerths(List<BerthSlotDTO> berths) {
        this.berths = berths;
    }

    public int getOccupiedCount() {
        return occupiedCount;
    }

    public void setOccupiedCount(int occupiedCount) {
        this.occupiedCount = occupiedCount;
    }

    public int getTotalCapacity() {
        return totalCapacity;
    }

    public void setTotalCapacity(int totalCapacity) {
        this.totalCapacity = totalCapacity;
    }
}
