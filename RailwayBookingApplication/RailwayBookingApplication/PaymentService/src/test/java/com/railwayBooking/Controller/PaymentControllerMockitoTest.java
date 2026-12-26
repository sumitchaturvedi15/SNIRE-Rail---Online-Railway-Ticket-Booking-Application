package com.railwayBooking.Controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.railwayBooking.DTO.PaymentRequest;
import com.railwayBooking.DTO.PaymentSuccessRequest;
import com.railwayBooking.Entity.Payment;
import com.railwayBooking.Service.PaymentService;

@ExtendWith(MockitoExtension.class)
class PaymentControllerMockitoTest {

    @Mock
    private PaymentService paymentService;

    @InjectMocks
    private PaymentController paymentController;

    @Test
    @DisplayName("Should route createOrder, paymentSuccess, and lookup through mocked PaymentService")
    void testPaymentControllerWithMockito() {
        PaymentRequest req = new PaymentRequest();
        req.setReservationId(5L);
        req.setAmount(1800.0);

        PaymentSuccessRequest success = new PaymentSuccessRequest();
        success.setOrderId("order_123");
        success.setPaymentId("pay_123");

        Payment p = new Payment();
        p.setOrderId("order_123");
        p.setPaymentStatus("SUCCESS");

        when(paymentService.createOrder(req)).thenReturn("{\"id\":\"order_123\"}");
        when(paymentService.paymentSuccess(success)).thenReturn("Payment Successful");
        when(paymentService.getPaymentByOrderId("order_123")).thenReturn(p);

        assertEquals("{\"id\":\"order_123\"}", paymentController.createOrder(req));
        assertEquals("Payment Successful", paymentController.paymentSuccess(success));
        assertEquals("SUCCESS", paymentController.getPaymentStatus("order_123").getPaymentStatus());

        verify(paymentService, times(1)).createOrder(any(PaymentRequest.class));
        verify(paymentService, times(1)).paymentSuccess(any(PaymentSuccessRequest.class));
    }
}
