package com.railwayBooking.DTO;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class TatkalBookingRequest {

    public static class PassengerInput {
        private String passengerName;
        private Integer age;
        private String gender;
        private String berthPreference;

        public String getPassengerName() {
            return passengerName;
        }

        public void setPassengerName(String passengerName) {
            this.passengerName = passengerName;
        }

        public Integer getAge() {
            return age;
        }

        public void setAge(Integer age) {
            this.age = age;
        }

        public String getGender() {
            return gender;
        }

        public void setGender(String gender) {
            this.gender = gender;
        }

        public String getBerthPreference() {
            return berthPreference;
        }

        public void setBerthPreference(String berthPreference) {
            this.berthPreference = berthPreference;
        }
    }

    @NotBlank(message = "Train Number is required")
    private String trainNumber;

    private String passengerName;

    private Integer passengerAge;

    private String passengerGender;

    @Min(1)
    @Max(4)
    private Integer seatsBooked = 1;

    @NotBlank(message = "Coach class is required")
    private String coachClass = "SL";

    private String berthPreference;

    private String boardingStation;

    private String destinationStation;

    @NotNull(message = "Journey date is required")
    private LocalDate journeyDate;

    private boolean demoBypassWindow = false;

    private List<PassengerInput> passengers;

    public String getTrainNumber() {
        return trainNumber;
    }

    public void setTrainNumber(String trainNumber) {
        this.trainNumber = trainNumber;
    }

    public String getPassengerName() {
        return passengerName;
    }

    public void setPassengerName(String passengerName) {
        this.passengerName = passengerName;
    }

    public Integer getPassengerAge() {
        return passengerAge;
    }

    public void setPassengerAge(Integer passengerAge) {
        this.passengerAge = passengerAge;
    }

    public String getPassengerGender() {
        return passengerGender;
    }

    public void setPassengerGender(String passengerGender) {
        this.passengerGender = passengerGender;
    }

    public Integer getSeatsBooked() {
        return seatsBooked;
    }

    public void setSeatsBooked(Integer seatsBooked) {
        this.seatsBooked = seatsBooked;
    }

    public String getCoachClass() {
        return coachClass;
    }

    public void setCoachClass(String coachClass) {
        this.coachClass = coachClass;
    }

    public String getBerthPreference() {
        return berthPreference;
    }

    public void setBerthPreference(String berthPreference) {
        this.berthPreference = berthPreference;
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

    public LocalDate getJourneyDate() {
        return journeyDate;
    }

    public void setJourneyDate(LocalDate journeyDate) {
        this.journeyDate = journeyDate;
    }

    public boolean isDemoBypassWindow() {
        return demoBypassWindow;
    }

    public void setDemoBypassWindow(boolean demoBypassWindow) {
        this.demoBypassWindow = demoBypassWindow;
    }

    public List<PassengerInput> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerInput> passengers) {
        this.passengers = passengers;
    }
}
