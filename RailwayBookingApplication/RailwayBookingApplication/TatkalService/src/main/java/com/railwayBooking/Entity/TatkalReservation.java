package com.railwayBooking.Entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonManagedReference;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Entity
@Table(name = "tatkal_reservations")
public class TatkalReservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long tatkalId;

    @NotNull(message = "Train Number is required")
    private String trainNumber;

    @NotBlank(message = "Passenger Name is required")
    private String passengerName;

    private Integer passengerAge;

    private String passengerGender;

    @Min(1)
    @Max(4)
    private Integer seatsBooked;

    private String coachClass;

    private String berthType;

    private String coachNumber;

    private String berthNumber;

    @Column(length = 500)
    private String allocatedBerthsSummary;

    private String berthPreference;

    private String boardingStation;

    private String destinationStation;

    @NotNull(message = "Journey Date is required")
    private LocalDate journeyDate;

    private Double baseFare;

    private Double tatkalSurcharge;

    private Double gstAmount;

    private Double convenienceFee;

    private Double totalFare;

    private Double dynamicMultiplier;

    private String pricingTier;

    @Column(length = 250)
    private String pricingNote;

    private String status; // PENDING_PAYMENT, CONFIRMED, WAITLIST, CANCELLED

    private String pnrNumber;

    private LocalDateTime bookingTime;

    private Integer waitlistNumber;

    private String bookingType; // TATKAL, TATKAL_WAITLIST

    private Integer confirmationProbability;

    private String bookedBy;

    @OneToMany(mappedBy = "tatkalReservation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JsonManagedReference
    private List<TatkalPassengerAllocation> passengers = new ArrayList<>();

    public TatkalReservation() {
    }

    public Long getTatkalId() {
        return tatkalId;
    }

    public void setTatkalId(Long tatkalId) {
        this.tatkalId = tatkalId;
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

    public Double getBaseFare() {
        return baseFare;
    }

    public void setBaseFare(Double baseFare) {
        this.baseFare = baseFare;
    }

    public Double getTatkalSurcharge() {
        return tatkalSurcharge;
    }

    public void setTatkalSurcharge(Double tatkalSurcharge) {
        this.tatkalSurcharge = tatkalSurcharge;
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

    public LocalDateTime getBookingTime() {
        return bookingTime;
    }

    public void setBookingTime(LocalDateTime bookingTime) {
        this.bookingTime = bookingTime;
    }

    public Integer getWaitlistNumber() {
        return waitlistNumber;
    }

    public void setWaitlistNumber(Integer waitlistNumber) {
        this.waitlistNumber = waitlistNumber;
    }

    public String getBookingType() {
        return bookingType;
    }

    public void setBookingType(String bookingType) {
        this.bookingType = bookingType;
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

    public List<TatkalPassengerAllocation> getPassengers() {
        return passengers;
    }

    public void setPassengers(List<TatkalPassengerAllocation> passengers) {
        this.passengers = passengers;
    }
}
