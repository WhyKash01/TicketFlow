package com.ticketflow.notification.mapper;

import com.ticketflow.common.dto.NotificationDto;
import com.ticketflow.notification.model.NotificationLog;
import org.springframework.stereotype.Component;

@Component
public class NotificationMapper {

    public NotificationDto toDto(NotificationLog log) {
        if (log == null) return null;
        return NotificationDto.builder()
                .id(log.getId())
                .recipient(log.getRecipient())
                .channel(log.getChannel())
                .subject(log.getSubject())
                .messageBody(log.getMessageBody())
                .templateCode(log.getTemplateCode())
                .bookingReference(log.getBookingReference())
                .bookingId(log.getBookingId())
                .userId(log.getUserId())
                .status(log.getStatus())
                .deliveryProvider(log.getDeliveryProvider())
                .isRead(Boolean.TRUE.equals(log.getIsRead()))
                .sentAt(log.getSentAt())
                .readAt(log.getReadAt())
                .build();
    }
}
