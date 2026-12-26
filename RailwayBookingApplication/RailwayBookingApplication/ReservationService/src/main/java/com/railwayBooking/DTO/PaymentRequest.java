package com.railwayBooking.DTO;

public class PaymentRequest {

    private Long reservationId;
    private Double amount;
    private String bookingCategory = "REGULAR"; // REGULAR or TATKAL

    public Long getReservationId() {
        return reservationId;
    }

    public void setReservationId(Long reservationId) {
        this.reservationId = reservationId;
    }

    public Double getAmount() {
        return amount;
    }

    public void setAmount(Double amount) {
        this.amount = amount;
    }

    public String getBookingCategory() {
        return bookingCategory;
    }

    public void setBookingCategory(String bookingCategory) {
        this.bookingCategory = bookingCategory;
    }
}
