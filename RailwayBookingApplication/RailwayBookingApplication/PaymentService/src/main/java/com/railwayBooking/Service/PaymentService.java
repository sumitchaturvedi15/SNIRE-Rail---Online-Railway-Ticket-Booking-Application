package com.railwayBooking.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.railwayBooking.DTO.PaymentRequest;
import com.railwayBooking.DTO.PaymentSuccessRequest;
import com.railwayBooking.Entity.Payment;
import com.railwayBooking.Feign.ReservationFeignClient;
import com.railwayBooking.Feign.TatkalFeignClient;
import com.railwayBooking.Messaging.PaymentEventPublisher;
import com.railwayBooking.Repository.PaymentRepository;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;

@Service
public class PaymentService {

    @Autowired
    private RazorpayClient razorpayClient;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private ReservationFeignClient reservationFeignClient;

    @Autowired
    private TatkalFeignClient tatkalFeignClient;

    @Autowired(required = false)
    private PaymentEventPublisher paymentEventPublisher;

    @Value("${razorpay.key:}")
    private String razorpayKey = "";

    @Value("${razorpay.secret:}")
    private String razorpaySecret = "";

    @Value("${razorpay.verify-signature:true}")
    private boolean verifySignature = true;

    @Value("${payment.allow-mock-fallback:false}")
    private boolean allowMockFallback = false;

    @Transactional
    public String createOrder(PaymentRequest request) {
        if (request == null || request.getReservationId() == null) {
            throw new IllegalArgumentException("Reservation ID is required");
        }
        if (request.getAmount() == null || request.getAmount() <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero");
        }

        String category = (request.getBookingCategory() != null && !request.getBookingCategory().isBlank())
                ? request.getBookingCategory().trim().toUpperCase()
                : "REGULAR";

        long amountInPaise = Math.round(request.getAmount() * 100);

        Optional<Payment> existingPending = paymentRepository
                .findFirstByReservationIdAndBookingCategoryAndPaymentStatusOrderByPaymentIdDesc(
                        request.getReservationId(), category, "PENDING");
        if (existingPending.isPresent()
                && existingPending.get().getAmount() != null
                && Math.round(existingPending.get().getAmount() * 100) == amountInPaise
                && existingPending.get().getOrderId() != null) {
            JSONObject existingJson = new JSONObject();
            existingJson.put("id", existingPending.get().getOrderId());
            existingJson.put("amount", amountInPaise);
            existingJson.put("currency", "INR");
            existingJson.put("receipt", ("TATKAL".equals(category) ? "tatkal_" : "receipt_") + request.getReservationId());
            existingJson.put("status", "created");
            attachPublicRazorpayKey(existingJson);
            return existingJson.toString();
        }

        boolean keysConfigured = razorpayKey != null && !razorpayKey.isBlank()
                && razorpaySecret != null && !razorpaySecret.isBlank();

        String orderId;
        String orderJson;
        if (!keysConfigured) {
            if (!allowMockFallback) {
                throw new IllegalStateException("Razorpay credentials are not configured.");
            }
            orderId = "order_rzp_" + System.currentTimeMillis();
            orderJson = buildMockOrderJson(orderId, amountInPaise, category, request.getReservationId());
        } else {
            try {
                JSONObject orderRequest = new JSONObject();
                orderRequest.put("amount", amountInPaise);
                orderRequest.put("currency", "INR");
                orderRequest.put("receipt", ("TATKAL".equals(category) ? "tatkal_" : "receipt_") + request.getReservationId());

                Order order = razorpayClient.orders.create(orderRequest);
                orderId = order.get("id").toString();
                JSONObject responseJson = new JSONObject(order.toString());
                attachPublicRazorpayKey(responseJson);
                orderJson = responseJson.toString();
            } catch (Exception e) {
                if (!allowMockFallback) {
                    throw new IllegalStateException("Payment gateway failed to create order. Please try again.", e);
                }
                System.err.println("Razorpay call failed (" + e.getMessage() + "), using fallback test order ID");
                orderId = "order_rzp_" + System.currentTimeMillis();
                orderJson = buildMockOrderJson(orderId, amountInPaise, category, request.getReservationId());
            }
        }

        Payment payment = new Payment();
        payment.setReservationId(request.getReservationId());
        payment.setAmount(request.getAmount());
        payment.setOrderId(orderId);
        payment.setPaymentStatus("PENDING");
        payment.setBookingCategory(category);

        Payment savedPayment = paymentRepository.save(payment);
        if (paymentEventPublisher != null) {
            paymentEventPublisher.publishOrderCreated(savedPayment);
        }

        return orderJson;
    }

    @Transactional
    public String paymentSuccess(PaymentSuccessRequest request) {
        if (request == null || request.getOrderId() == null || request.getOrderId().isBlank()) {
            throw new IllegalArgumentException("Order ID is required");
        }

        String orderId = request.getOrderId().trim();
        Payment payment = paymentRepository.findByOrderId(orderId);

        if (payment == null) {
            return "Order Not Found";
        }

        String currentStatus = payment.getPaymentStatus();
        if ("CANCELLED".equalsIgnoreCase(currentStatus)
                || "REFUND_INITIATED".equalsIgnoreCase(currentStatus)
                || "REFUNDED".equalsIgnoreCase(currentStatus)) {
            throw new IllegalArgumentException("Cannot complete payment for a " + currentStatus + " order");
        }

        boolean newlySucceeded = !"SUCCESS".equalsIgnoreCase(currentStatus);
        if (newlySucceeded) {
            boolean isMockOrder = orderId.startsWith("order_rzp_");
            if (isMockOrder && !allowMockFallback) {
                throw new IllegalArgumentException("Mock orders are disabled in this environment");
            }

            if (verifySignature && !(allowMockFallback && isMockOrder)) {
                verifyRazorpaySignature(orderId, request.getPaymentId(), request.getRazorpaySignature());
            }

            payment.setRazorpayPaymentId(
                    request.getPaymentId() != null && !request.getPaymentId().isBlank()
                            ? request.getPaymentId().trim()
                            : "pay_" + System.currentTimeMillis());
            payment.setPaymentStatus("SUCCESS");
            Payment saved = paymentRepository.save(payment);
            Payment payload = saved != null ? saved : payment;

            if (paymentEventPublisher != null) {
                paymentEventPublisher.publishPaymentSucceeded(payload);
            }

            try {
                if ("TATKAL".equalsIgnoreCase(payload.getBookingCategory())) {
                    tatkalFeignClient.confirmTatkal(payload.getReservationId());
                } else {
                    reservationFeignClient.confirmReservation(payload.getReservationId());
                }
            } catch (Exception e) {
                System.err.println("Warning: Synchronous Feign confirm failed (RabbitMQ consumer will complete confirmation): " + e.getMessage());
            }
        }

        return "Payment Successful";
    }

    private void attachPublicRazorpayKey(JSONObject json) {
        if (razorpayKey != null && !razorpayKey.isBlank()) {
            json.put("keyId", razorpayKey.trim());
        }
    }

    private String buildMockOrderJson(String orderId, long amountInPaise, String category, Long reservationId) {
        JSONObject mock = new JSONObject();
        mock.put("id", orderId);
        mock.put("amount", amountInPaise);
        mock.put("currency", "INR");
        mock.put("receipt", ("TATKAL".equals(category) ? "tatkal_" : "receipt_") + reservationId);
        mock.put("status", "created");
        return mock.toString();
    }

    private void verifyRazorpaySignature(String orderId, String paymentId, String signature) {
        if (razorpaySecret == null || razorpaySecret.isBlank()) {
            throw new IllegalStateException("Razorpay secret is not configured for signature verification");
        }
        if (paymentId == null || paymentId.isBlank() || signature == null || signature.isBlank()) {
            throw new IllegalArgumentException("Missing payment ID or Razorpay signature");
        }
        String expected = computeHmacSha256Hex(orderId + "|" + paymentId.trim(), razorpaySecret.trim());
        byte[] expectedBytes = expected.getBytes(StandardCharsets.UTF_8);
        byte[] providedBytes = signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expectedBytes, providedBytes)) {
            throw new IllegalArgumentException("Invalid Razorpay payment signature");
        }
    }

    static String computeHmacSha256Hex(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to compute Razorpay signature", e);
        }
    }

    public Payment getPaymentByOrderId(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            return null;
        }
        return paymentRepository.findByOrderId(orderId.trim());
    }

    public List<Payment> getPaymentsByReservation(Long reservationId, String bookingCategory) {
        if (reservationId == null) {
            return List.of();
        }
        if (bookingCategory != null && !bookingCategory.isBlank()) {
            return paymentRepository.findByReservationIdAndBookingCategoryOrderByPaymentIdDesc(
                    reservationId, bookingCategory.trim().toUpperCase());
        }
        return paymentRepository.findByReservationIdOrderByPaymentIdDesc(reservationId);
    }

    public List<Payment> getRecentPayments() {
        return paymentRepository.findTop50ByOrderByPaymentIdDesc();
    }
}
