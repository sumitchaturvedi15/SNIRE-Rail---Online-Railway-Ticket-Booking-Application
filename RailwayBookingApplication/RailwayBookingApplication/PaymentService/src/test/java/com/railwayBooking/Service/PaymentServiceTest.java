package com.railwayBooking.Service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.json.JSONObject;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.railwayBooking.DTO.PaymentRequest;
import com.railwayBooking.DTO.PaymentSuccessRequest;
import com.railwayBooking.Entity.Payment;
import com.railwayBooking.Feign.ReservationFeignClient;
import com.railwayBooking.Feign.TatkalFeignClient;
import com.railwayBooking.Messaging.BookingCancelledConsumer;
import com.railwayBooking.Messaging.PaymentEventPublisher;
import com.railwayBooking.Messaging.RailwayEvent;
import com.railwayBooking.Repository.PaymentRepository;
import com.razorpay.RazorpayClient;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private RazorpayClient razorpayClient;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ReservationFeignClient reservationFeignClient;

    @Mock
    private TatkalFeignClient tatkalFeignClient;

    @InjectMocks
    private PaymentService paymentService;

    @Test
    @DisplayName("Should confirm Tatkal booking via TatkalFeignClient when bookingCategory is TATKAL")
    void testTatkalPaymentConfirmationRouting() {
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "allowMockFallback", true);
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "verifySignature", false);

        PaymentRequest req = new PaymentRequest();
        req.setReservationId(10L);
        req.setAmount(1200.0);
        req.setBookingCategory("TATKAL");

        when(paymentRepository.findFirstByReservationIdAndBookingCategoryAndPaymentStatusOrderByPaymentIdDesc(
                10L, "TATKAL", "PENDING")).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        String json = paymentService.createOrder(req);
        JSONObject obj = new JSONObject(json);
        String orderId = obj.getString("id");

        Payment pending = new Payment();
        pending.setPaymentId(1L);
        pending.setReservationId(10L);
        pending.setOrderId(orderId);
        pending.setBookingCategory("TATKAL");
        pending.setPaymentStatus("PENDING");

        when(paymentRepository.findByOrderId(orderId)).thenReturn(pending);

        PaymentSuccessRequest success = new PaymentSuccessRequest();
        success.setOrderId(orderId);
        success.setPaymentId("pay_tkl_1");

        String result = paymentService.paymentSuccess(success);
        assertEquals("Payment Successful", result);
        assertEquals("SUCCESS", pending.getPaymentStatus());
        verify(tatkalFeignClient, times(1)).confirmTatkal(10L);
        verify(reservationFeignClient, never()).confirmReservation(any());
    }

    @Test
    @DisplayName("Should publish payment success event and handle RabbitMQ booking cancellation for refunds")
    void testRabbitMqPublisherAndCancellationConsumer() {
        PaymentEventPublisher publisher = mock(PaymentEventPublisher.class);
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "paymentEventPublisher", publisher);
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "allowMockFallback", true);
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "verifySignature", false);

        Payment paid = new Payment();
        paid.setPaymentId(2L);
        paid.setReservationId(88L);
        paid.setOrderId("order_88");
        paid.setBookingCategory("REGULAR");
        paid.setPaymentStatus("PENDING");
        paid.setAmount(950.0);

        when(paymentRepository.findByOrderId("order_88")).thenReturn(paid);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentSuccessRequest success = new PaymentSuccessRequest();
        success.setOrderId("order_88");
        success.setPaymentId("pay_88");
        paymentService.paymentSuccess(success);

        verify(publisher, times(1)).publishPaymentSucceeded(paid);
        assertEquals("SUCCESS", paid.getPaymentStatus());

        BookingCancelledConsumer consumer = new BookingCancelledConsumer();
        org.springframework.test.util.ReflectionTestUtils.setField(consumer, "paymentRepository", paymentRepository);
        when(paymentRepository.findByReservationIdAndBookingCategory(88L, "REGULAR")).thenReturn(java.util.List.of(paid));

        RailwayEvent cancelEv = new RailwayEvent();
        cancelEv.setReservationId(88L);
        cancelEv.setBookingCategory("REGULAR");
        consumer.onBookingCancelled(cancelEv);

        assertEquals("REFUND_INITIATED", paid.getPaymentStatus());

        // Attempting paymentSuccess on REFUND_INITIATED or CANCELLED order must fail cleanly
        PaymentSuccessRequest retryAfterCancel = new PaymentSuccessRequest();
        retryAfterCancel.setOrderId("order_88");
        retryAfterCancel.setPaymentId("pay_88");
        assertThrows(IllegalArgumentException.class, () -> paymentService.paymentSuccess(retryAfterCancel));
    }

    @Test
    @DisplayName("Should keep paymentSuccess idempotent and publish refund/cancel events via BookingCancelledConsumer")
    void testIdempotentPaymentSuccessAndCancelEvents() {
        PaymentEventPublisher publisher = mock(PaymentEventPublisher.class);
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "paymentEventPublisher", publisher);
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "allowMockFallback", true);
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "verifySignature", false);

        Payment alreadyPaid = new Payment();
        alreadyPaid.setPaymentId(3L);
        alreadyPaid.setReservationId(99L);
        alreadyPaid.setOrderId("order_99");
        alreadyPaid.setBookingCategory("REGULAR");
        alreadyPaid.setPaymentStatus("SUCCESS");
        alreadyPaid.setAmount(1200.0);

        when(paymentRepository.findByOrderId("order_99")).thenReturn(alreadyPaid);
        PaymentSuccessRequest dupReq = new PaymentSuccessRequest();
        dupReq.setOrderId("order_99");
        dupReq.setPaymentId("pay_dup");

        assertEquals("Payment Successful", paymentService.paymentSuccess(dupReq));
        verify(publisher, never()).publishPaymentSucceeded(any());
        verify(reservationFeignClient, never()).confirmReservation(any());

        BookingCancelledConsumer consumer = new BookingCancelledConsumer();
        org.springframework.test.util.ReflectionTestUtils.setField(consumer, "paymentRepository", paymentRepository);
        org.springframework.test.util.ReflectionTestUtils.setField(consumer, "paymentEventPublisher", publisher);

        Payment pendingLegacy = new Payment();
        pendingLegacy.setPaymentId(4L);
        pendingLegacy.setReservationId(105L);
        pendingLegacy.setOrderId("order_105");
        pendingLegacy.setBookingCategory(null);
        pendingLegacy.setPaymentStatus("PENDING");

        when(paymentRepository.findByReservationIdAndBookingCategory(105L, "REGULAR")).thenReturn(java.util.List.of());
        when(paymentRepository.findByReservationIdOrderByPaymentIdDesc(105L)).thenReturn(java.util.List.of(pendingLegacy));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        RailwayEvent cancelEv = new RailwayEvent();
        cancelEv.setReservationId(105L);
        cancelEv.setBookingCategory("REGULAR");
        consumer.onBookingCancelled(cancelEv);

        assertEquals("CANCELLED", pendingLegacy.getPaymentStatus());
        verify(publisher, times(1)).publishPaymentCancelled(pendingLegacy);
    }

    @Test
    @DisplayName("Should enforce Razorpay HMAC signature verification when enabled")
    void testSignatureVerification() {
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "razorpaySecret", "test_secret_123");
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "verifySignature", true);
        org.springframework.test.util.ReflectionTestUtils.setField(paymentService, "allowMockFallback", false);

        Payment pending = new Payment();
        pending.setPaymentId(5L);
        pending.setReservationId(50L);
        pending.setOrderId("order_live_50");
        pending.setBookingCategory("REGULAR");
        pending.setPaymentStatus("PENDING");
        when(paymentRepository.findByOrderId("order_live_50")).thenReturn(pending);

        PaymentSuccessRequest badReq = new PaymentSuccessRequest();
        badReq.setOrderId("order_live_50");
        badReq.setPaymentId("pay_live_50");
        badReq.setRazorpaySignature("invalid_sig");
        assertThrows(IllegalArgumentException.class, () -> paymentService.paymentSuccess(badReq));

        String validSig = PaymentService.computeHmacSha256Hex("order_live_50|pay_live_50", "test_secret_123");
        PaymentSuccessRequest goodReq = new PaymentSuccessRequest();
        goodReq.setOrderId("order_live_50");
        goodReq.setPaymentId("pay_live_50");
        goodReq.setRazorpaySignature(validSig);
        assertEquals("Payment Successful", paymentService.paymentSuccess(goodReq));
        assertEquals("SUCCESS", pending.getPaymentStatus());
    }
}
