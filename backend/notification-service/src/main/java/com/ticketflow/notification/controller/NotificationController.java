package com.ticketflow.notification.controller;

import com.ticketflow.common.dto.ApiResponse;
import com.ticketflow.common.dto.NotificationDto;
import com.ticketflow.notification.service.TicketNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class NotificationController {

    private final TicketNotificationService notificationService;

    @GetMapping("/my-notifications")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> getMyNotifications(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestParam(required = false) String userId) {
        String effectiveUserId = (headerUserId != null && !headerUserId.isBlank()) ? headerUserId : userId;
        if (effectiveUserId == null || effectiveUserId.isBlank()) {
            throw new IllegalArgumentException("User identity is required.");
        }
        List<NotificationDto> logs = notificationService.getNotificationsForUser(effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(logs, "My notifications fetched"));
    }

    @GetMapping("/my-notifications/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestParam(required = false) String userId) {
        String effectiveUserId = (headerUserId != null && !headerUserId.isBlank()) ? headerUserId : userId;
        if (effectiveUserId == null || effectiveUserId.isBlank()) {
            throw new IllegalArgumentException("User identity is required.");
        }
        long count = notificationService.getUnreadCount(effectiveUserId);
        return ResponseEntity.ok(ApiResponse.success(Map.of("unreadCount", count), "Unread count fetched"));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<ApiResponse<NotificationDto>> markAsRead(@PathVariable Long id) {
        return notificationService.markAsRead(id)
                .map(dto -> ResponseEntity.ok(ApiResponse.success(dto, "Notification marked as read")))
                .orElse(ResponseEntity.status(404).body(ApiResponse.failure("Notification not found: " + id)));
    }

    @PatchMapping("/my-notifications/read-all")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markAllAsRead(
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestParam(required = false) String userId) {
        String effectiveUserId = (headerUserId != null && !headerUserId.isBlank()) ? headerUserId : userId;
        if (effectiveUserId == null || effectiveUserId.isBlank()) {
            throw new IllegalArgumentException("User identity is required.");
        }
        int updated = notificationService.markAllAsRead(effectiveUserId);
        return ResponseEntity
                .ok(ApiResponse.success(Map.of("markedRead", updated), "All notifications marked as read"));
    }

    @GetMapping("/booking/{bookingReference}")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> getBookingNotifications(
            @PathVariable String bookingReference) {
        List<NotificationDto> logs = notificationService.getNotificationsForBooking(bookingReference);
        return ResponseEntity.ok(ApiResponse.success(logs, "Notification history fetched for booking reference"));
    }

    @GetMapping("/user/{userId}")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> getUserNotifications(
            @PathVariable String userId) {
        List<NotificationDto> logs = notificationService.getNotificationsForUser(userId);
        return ResponseEntity.ok(ApiResponse.success(logs, "Notification history fetched for user"));
    }

    @GetMapping("/recipient/{recipient}")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> getRecipientNotifications(
            @PathVariable String recipient) {
        List<NotificationDto> logs = notificationService.getNotificationsForRecipient(recipient);
        return ResponseEntity.ok(ApiResponse.success(logs, "Notification history fetched for recipient"));
    }
}
