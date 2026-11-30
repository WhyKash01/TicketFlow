package com.ticketflow.payment.controller;

import com.ticketflow.common.dto.ApiResponse;
import com.ticketflow.common.dto.PaymentRequest;
import com.ticketflow.common.dto.PaymentResponse;
import com.ticketflow.common.dto.RefundRequest;
import com.ticketflow.common.dto.RefundResponse;
import com.ticketflow.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class PaymentController {

    private final PaymentService paymentService;

    @PostMapping("/process")
    public ResponseEntity<ApiResponse<PaymentResponse>> processPayment(@RequestBody PaymentRequest request) {
        PaymentResponse response = paymentService.processPayment(request);
        if ("SUCCESS".equals(response.getStatus().name())) {
            return ResponseEntity.ok(ApiResponse.success(response, "Payment processed successfully"));
        } else {
            return ResponseEntity.status(400).body(ApiResponse.failure("Payment failed: " + response.getFailureReason()));
        }
    }

    @PostMapping("/refund")
    public ResponseEntity<ApiResponse<RefundResponse>> processRefund(@RequestBody RefundRequest request) {
        RefundResponse response = paymentService.processRefund(request);
        return ResponseEntity.ok(ApiResponse.success(response, "Refund processed successfully"));
    }

    @GetMapping("/{transactionId}")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPayment(@PathVariable String transactionId) {
        return paymentService.getPaymentResponseById(transactionId)
                .map(tx -> ResponseEntity.ok(ApiResponse.success(tx, "Transaction details found")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Transaction not found: " + transactionId)));
    }

    @GetMapping("/booking/{bookingId}")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPaymentByBooking(@PathVariable String bookingId) {
        return paymentService.getPaymentResponseByBookingId(bookingId)
                .map(tx -> ResponseEntity.ok(ApiResponse.success(tx, "Transaction found")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("No transaction found for booking: " + bookingId)));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> getPaymentsByUser(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable String userId) {
        String effectiveUserId = (headerUserId != null && !headerUserId.isBlank()) ? headerUserId : userId;
        List<PaymentResponse> payments = paymentService.getPaymentResponsesByUserId(effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(payments, "User payment history retrieved"));
    }

    @GetMapping("/{transactionId}/refunds")
    public ResponseEntity<ApiResponse<List<RefundResponse>>> getRefundsByTransaction(@PathVariable String transactionId) {
        List<RefundResponse> refunds = paymentService.getRefundResponsesByTransactionId(transactionId);
        return ResponseEntity.ok(ApiResponse.success(refunds, "Refunds retrieved"));
    }

    @GetMapping("/booking/{bookingId}/refunds")
    public ResponseEntity<ApiResponse<List<RefundResponse>>> getRefundsByBooking(@PathVariable String bookingId) {
        List<RefundResponse> refunds = paymentService.getRefundResponsesByBookingId(bookingId);
        return ResponseEntity.ok(ApiResponse.success(refunds, "Refunds retrieved"));
    }
}
