package com.ticketflow.booking.service;

import com.ticketflow.common.enums.SeatStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Broadcasts real-time seat lock/unlock/booked events per show over Server-Sent Events (SSE).
 */
@Service
@Slf4j
public class SeatEventBroadcastService {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L; // 30 minutes
    private final Map<Long, CopyOnWriteArrayList<SseEmitter>> emittersByShow = new ConcurrentHashMap<>();

    public SseEmitter subscribe(Long showId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByShow.computeIfAbsent(showId, id -> new CopyOnWriteArrayList<>());
        emitters.add(emitter);

        Runnable cleanup = () -> emitters.remove(emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(ex -> cleanup.run());

        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(Map.of("showId", showId, "timestamp", Instant.now().toEpochMilli())));
        } catch (IOException e) {
            cleanup.run();
        }

        return emitter;
    }

    public void broadcastSeatUpdate(Long showId, List<Long> seatIds, SeatStatus status, String userId) {
        if (showId == null || seatIds == null || seatIds.isEmpty()) {
            return;
        }
        CopyOnWriteArrayList<SseEmitter> emitters = emittersByShow.get(showId);
        if (emitters == null || emitters.isEmpty()) {
            return;
        }

        Map<String, Object> payload = Map.of(
                "showId", showId,
                "seatIds", seatIds,
                "status", status.name(),
                "lockedByUserId", userId != null ? userId : "",
                "timestamp", Instant.now().toEpochMilli()
        );

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event().name("seat-update").data(payload));
            } catch (Exception e) {
                emitters.remove(emitter);
                log.debug("Removed stale SSE subscriber for show {}", showId);
            }
        }
    }
}
