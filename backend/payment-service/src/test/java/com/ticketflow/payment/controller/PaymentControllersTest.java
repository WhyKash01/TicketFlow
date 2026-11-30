package com.ticketflow.payment.controller;

import com.ticketflow.common.dto.PaymentResponse;
import com.ticketflow.common.dto.RefundResponse;
import com.ticketflow.common.enums.PaymentProvider;
import com.ticketflow.common.enums.PaymentStatus;
import com.ticketflow.payment.exception.PaymentExceptionHandler;
import com.ticketflow.payment.security.WebhookSignatureVerifier;
import com.ticketflow.payment.service.PaymentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {PaymentController.class, PaymentWebhookController.class})
@Import({PaymentExceptionHandler.class, WebhookSignatureVerifier.class})
class PaymentControllersTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private WebhookSignatureVerifier signatureVerifier;

    @MockBean
    private PaymentService paymentService;

    @Test
    @DisplayName("POST /api/payments/process returns 200 on SUCCESS and 409 on in-flight conflict")
    void testProcessPayment() throws Exception {
        when(paymentService.processPayment(any())).thenReturn(PaymentResponse.builder()
                .transactionId("TX-1")
                .bookingId("b-1")
                .amount(new BigDecimal("490.00"))
                .status(PaymentStatus.SUCCESS)
                .provider(PaymentProvider.MOCK)
                .build());

        mockMvc.perform(post("/api/payments/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"b-1\",\"userId\":\"u-1\",\"amount\":490.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.transactionId", is("TX-1")));

        when(paymentService.processPayment(any()))
                .thenThrow(new IllegalStateException("Payment is already in progress"));

        mockMvc.perform(post("/api/payments/process")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"b-1\",\"userId\":\"u-1\",\"amount\":490.00}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("POST /api/payments/refund returns 200 on success and 400 on invalid refund")
    void testRefundEndpoint() throws Exception {
        when(paymentService.processRefund(any())).thenReturn(RefundResponse.builder()
                .refundId("ref-1")
                .transactionId("TX-1")
                .bookingId("b-1")
                .refundAmount(new BigDecimal("490.00"))
                .status("REFUND_SUCCESS")
                .build());

        mockMvc.perform(post("/api/payments/refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"b-1\",\"amount\":490.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status", is("REFUND_SUCCESS")));

        when(paymentService.processRefund(any()))
                .thenThrow(new IllegalArgumentException("Refund amount exceeds original transaction amount"));

        mockMvc.perform(post("/api/payments/refund")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bookingId\":\"b-1\",\"amount\":9999.00}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("GET /api/payments/user/{userId} honors X-User-Id header")
    void testGetUserPayments() throws Exception {
        when(paymentService.getPaymentResponsesByUserId("user-from-jwt")).thenReturn(List.of(
                PaymentResponse.builder().transactionId("TX-U1").bookingId("b-1").status(PaymentStatus.SUCCESS).build()
        ));

        mockMvc.perform(get("/api/payments/user/ignored-path-id")
                        .header("X-User-Id", "user-from-jwt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].transactionId", is("TX-U1")));
    }

    @Test
    @DisplayName("POST /api/payments/webhook/{provider} rejects invalid HMAC signature and accepts valid signature")
    void testWebhookHmacVerification() throws Exception {
        String payload = "{\"eventId\":\"evt_1\",\"eventType\":\"payment.captured\",\"bookingId\":\"b-1\",\"transactionId\":\"TX-1\",\"gatewayReference\":\"pay_abc\"}";
        String validSig = signatureVerifier.computeHmacHex(payload);

        // 1. Forged signature -> 401
        mockMvc.perform(post("/api/payments/webhook/razorpay")
                        .header("X-Webhook-Signature", "forged-bad-signature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)));

        // 2. Valid HMAC-SHA256 signature -> 200
        when(paymentService.handleWebhookEvent(
                eq(PaymentProvider.RAZORPAY), eq("evt_1"), eq("payment.captured"),
                eq("b-1"), eq("TX-1"), eq("pay_abc"), eq(null)))
                .thenReturn(Map.of("processed", true, "status", "SUCCESS"));

        mockMvc.perform(post("/api/payments/webhook/razorpay")
                        .header("X-Webhook-Signature", validSig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.processed", is(true)));
    }
}
