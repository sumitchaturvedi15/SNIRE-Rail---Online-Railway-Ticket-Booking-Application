package com.railwayBooking.Entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long reservationId;

    @NotNull(message = "Train Number is required")
    private String trainNumber;

    @NotBlank(message = "Passenger Name is required")
    private String passengerName;

    @NotNull(message = "Seats Booked is required")
    @Min(value = 1, message = "Minimum 1 seat required")
    private Integer seatsBooked;

    private String status;

    private String pnrNumber;

    @Column(nullable = false, columnDefinition = "VARCHAR(10) DEFAULT 'SL'")
    private String coachClass = "SL"; // SL, 3A, 2A, 1A, CC

    private String berthType; // LOWER, MIDDLE, UPPER, SIDE_LOWER, SIDE_UPPER, WINDOW, AISLE

    private String coachNumber; // e.g. S1, B1, A1, H1, C1

    private String berthNumber; // e.g. 12 or "12, 15"

    @Column(length = 500)
    private String allocatedBerthsSummary;

    @JsonProperty("isTatkal")
    @Column(nullable = false, columnDefinition = "TINYINT(1) DEFAULT 0")
    private boolean isTatkal = false;

    private Integer passengerAge;

    private String passengerGender;

    private String boardingStation;

    private String destinationStation;

    private LocalDate journeyDate;

    @Column(nullable = false, columnDefinition = "VARCHAR(20) DEFAULT 'GENERAL'")
    private String bookingType = "GENERAL"; // GENERAL, TATKAL, RAC, WAITLIST

    private Integer waitlistNumber;

    private String berthPreference;

    private Double baseFare;

    private Double gstAmount;

    private Double convenienceFee;

    private Double totalFare;

    private Double dynamicMultiplier;

    private String pricingTier;

    @Column(length = 250)
    private String pricingNote;

    private Integer confirmationProbability; // 0-100

    private String bookedBy;

    private LocalDateTime createdAt;

    @OneToMany(mappedBy = "reservation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JsonManagedReference
    private List<PassengerAllocation> passengers = new ArrayList<>();

    public Reservation() {
    }

    public Long getReservationId() {
        return reservationId;
    }

    public void setReservationId(Long reservationId) {
        this.reservationId = reservationId;
    }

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

    public Integer getSeatsBooked() {
        return seatsBooked;
    }

    public void setSeatsBooked(Integer seatsBooked) {
        this.seatsBooked = seatsBooked;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getPnrNumber() {
        return pnrNumber;
    }

    public void setPnrNumber(String pnrNumber) {
        this.pnrNumber = pnrNumber;
    }

    public String getCoachClass() {
        return coachClass;
    }

    public void setCoachClass(String coachClass) {
        this.coachClass = coachClass;
    }

    public String getBerthType() {
        return berthType;
    }

    public void setBerthType(String berthType) {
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

    public String getAllocatedBerthsSummary() {
        return allocatedBerthsSummary;
    }

    public void setAllocatedBerthsSummary(String allocatedBerthsSummary) {
        this.allocatedBerthsSummary = allocatedBerthsSummary;
    }

    @JsonProperty("isTatkal")
    public boolean isTatkal() {
        return isTatkal;
    }

    @JsonProperty("isTatkal")
    public void setTatkal(boolean tatkal) {
        isTatkal = tatkal;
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

    public String getBookingType() {
        return bookingType;
    }

    public void setBookingType(String bookingType) {
        this.bookingType = bookingType;
    }

    public Integer getWaitlistNumber() {
        return waitlistNumber;
    }

    public void setWaitlistNumber(Integer waitlistNumber) {
        this.waitlistNumber = waitlistNumber;
    }

    public String getBerthPreference() {
        return berthPreference;
    }

    public void setBerthPreference(String berthPreference) {
        this.berthPreference = berthPreference;
    }

    public Double getBaseFare() {
        return baseFare;
    }

    public void setBaseFare(Double baseFare) {
        this.baseFare = baseFare;
    }

    public Double getGstAmount() {
        return gstAmount;
    }

    public void setGstAmount(Double gstAmount) {
        this.gstAmount = gstAmount;
    }

    public Double getConvenienceFee() {
        return convenienceFee;
    }

    public void setConvenienceFee(Double convenienceFee) {
        this.convenienceFee = convenienceFee;
    }

    public Double getTotalFare() {
        return totalFare;
    }

    public void setTotalFare(Double totalFare) {
        this.totalFare = totalFare;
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

    public String getPricingNote() {
        return pricingNote;
    }

    public void setPricingNote(String pricingNote) {
        this.pricingNote = pricingNote;
    }

    public Integer getConfirmationProbability() {
        return confirmationProbability;
    }

    public void setConfirmationProbability(Integer confirmationProbability) {
        this.confirmationProbability = confirmationProbability;
    }

    public String getBookedBy() {
        return bookedBy;
    }

    public void setBookedBy(String bookedBy) {
        this.bookedBy = bookedBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public List<PassengerAllocation> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<PassengerAllocation> passengers) {
        this.passengers = passengers;
    }
}
