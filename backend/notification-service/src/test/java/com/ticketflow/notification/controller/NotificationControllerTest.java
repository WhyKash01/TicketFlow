package com.ticketflow.notification.controller;

import com.ticketflow.common.dto.NotificationDto;
import com.ticketflow.common.enums.NotificationChannel;
import com.ticketflow.notification.exception.NotificationExceptionHandler;
import com.ticketflow.notification.service.TicketNotificationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import(NotificationExceptionHandler.class)
class NotificationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private TicketNotificationService notificationService;

    @Test
    @DisplayName("GET /api/notifications/my-notifications returns feed for X-User-Id and 400 when missing")
    void testMyNotifications() throws Exception {
        NotificationDto dto = NotificationDto.builder()
                .id(1L)
                .userId("u-1")
                .channel(NotificationChannel.EMAIL)
                .subject("Ticket Confirmed")
                .isRead(false)
                .build();
        when(notificationService.getNotificationsForUser("u-1")).thenReturn(List.of(dto));

        mockMvc.perform(get("/api/notifications/my-notifications").header("X-User-Id", "u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].subject", is("Ticket Confirmed")));

        mockMvc.perform(get("/api/notifications/my-notifications"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("GET /api/notifications/my-notifications/unread-count returns count")
    void testUnreadCount() throws Exception {
        when(notificationService.getUnreadCount("u-1")).thenReturn(3L);

        mockMvc.perform(get("/api/notifications/my-notifications/unread-count").header("X-User-Id", "u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount", is(3)));
    }

    @Test
    @DisplayName("PATCH /api/notifications/{id}/read marks read or returns 404 when missing")
    void testMarkAsRead() throws Exception {
        NotificationDto dto = NotificationDto.builder().id(5L).isRead(true).build();
        when(notificationService.markAsRead(5L)).thenReturn(Optional.of(dto));
        when(notificationService.markAsRead(999L)).thenReturn(Optional.empty());

        mockMvc.perform(patch("/api/notifications/5/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.isRead", is(true)));

        mockMvc.perform(patch("/api/notifications/999/read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    @DisplayName("PATCH /api/notifications/my-notifications/read-all marks all user notifications read")
    void testMarkAllAsRead() throws Exception {
        when(notificationService.markAllAsRead("u-1")).thenReturn(4);

        mockMvc.perform(patch("/api/notifications/my-notifications/read-all").header("X-User-Id", "u-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.markedRead", is(4)));
    }
}
