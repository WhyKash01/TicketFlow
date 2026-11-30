package com.ticketflow.payment.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketflow.common.dto.ApiResponse;
import com.ticketflow.common.enums.PaymentProvider;
import com.ticketflow.payment.security.WebhookSignatureVerifier;
import com.ticketflow.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments/webhook")
@RequiredArgsConstructor
@Slf4j
public class PaymentWebhookController {

    private final WebhookSignatureVerifier signatureVerifier;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    @PostMapping("/{provider}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleWebhook(
            @PathVariable String provider,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestBody String rawPayload) {

        if (!signatureVerifier.isValidSignature(rawPayload, signature)) {
            log.warn("Rejected webhook for provider={} due to invalid or missing X-Webhook-Signature", provider);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(ApiResponse.failure("Invalid webhook signature"));
        }

        PaymentProvider paymentProvider;
        try {
            paymentProvider = PaymentProvider.valueOf(provider.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.failure("Unsupported payment provider: " + provider));
        }

        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            String eventId = textOrNull(root, "eventId");
            String eventType = textOrNull(root, "eventType");
            String bookingId = textOrNull(root, "bookingId");
            String transactionId = textOrNull(root, "transactionId");
            String gatewayReference = textOrNull(root, "gatewayReference");
            String failureReason = textOrNull(root, "failureReason");

            Map<String, Object> result = paymentService.handleWebhookEvent(
                    paymentProvider, eventId, eventType, bookingId, transactionId, gatewayReference, failureReason);
            return ResponseEntity.ok(ApiResponse.success(result, "Webhook processed"));
        } catch (Exception e) {
            log.error("Failed to parse webhook payload: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(ApiResponse.failure("Malformed webhook payload: " + e.getMessage()));
        }
    }

    private String textOrNull(JsonNode root, String field) {
        JsonNode node = root.get(field);
        return (node != null && !node.isNull()) ? node.asText() : null;
    }
}
