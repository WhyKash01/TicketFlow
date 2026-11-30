package com.ticketflow.common.dto;

import com.ticketflow.common.enums.NotificationChannel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationDto {
    private Long id;
    private String recipient;
    private NotificationChannel channel;
    private String subject;
    private String messageBody;
    private String templateCode;
    private String bookingReference;
    private String bookingId;
    private String userId;
    private String status;
    private String deliveryProvider;
    private Boolean isRead;
    private LocalDateTime sentAt;
    private LocalDateTime readAt;
}
