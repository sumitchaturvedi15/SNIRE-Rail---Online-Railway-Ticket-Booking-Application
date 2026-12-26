package com.railwayBooking.Controller;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import com.railwayBooking.DTO.PaymentRequest;
import com.railwayBooking.Service.PaymentService;
import com.railwayBooking.DTO.PaymentSuccessRequest;
import com.railwayBooking.Entity.Payment;

@RestController
@RequestMapping("/payment")
public class PaymentController {

    @Autowired
    private PaymentService paymentService;

    @PostMapping("/create-order")
    public String createOrder(@RequestBody PaymentRequest request) {
        return paymentService.createOrder(request);
    }
    
    @PostMapping("/success")
    public String paymentSuccess(
            @RequestBody PaymentSuccessRequest request) {

        return paymentService.paymentSuccess(request);
    }

    @GetMapping("/reservation/{reservationId}")
    public List<Payment> getPaymentsByReservation(
            @PathVariable("reservationId") Long reservationId,
            @RequestParam(value = "category", required = false) String category) {
        return paymentService.getPaymentsByReservation(reservationId, category);
    }

    @GetMapping("/all")
    public List<Payment> getRecentPayments() {
        return paymentService.getRecentPayments();
    }
    
    @GetMapping("/{orderId}")
    public Payment getPaymentStatus(
            @PathVariable("orderId") String orderId) {

        return paymentService.getPaymentByOrderId(orderId);
    }
}
