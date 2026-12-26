package com.railwayBooking.Messaging;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

import org.springframework.stereotype.Component;

/**
 * Tracks recent booking/cancellation velocity per train received via RabbitMQ
 * to feed real-time demand surge into DynamicPricingService.
 */
@Component
public class TrainDemandTracker {

    private static final long WINDOW_MILLIS = 30 * 60 * 1000L; // 30-minute sliding window
    private static final int MAX_RECENT_EVENTS = 50;
    private static final int MAX_SEEN_EVENT_IDS = 500;

    private final Map<String, Deque<Instant>> bookingTimestamps = new ConcurrentHashMap<>();
    private final Deque<RailwayEvent> recentEvents = new ConcurrentLinkedDeque<>();
    private final Set<String> seenEventIds = new HashSet<>();
    private final Deque<String> seenEventOrder = new ArrayDeque<>();

    public void recordEvent(RailwayEvent event) {
        if (event == null) {
            return;
        }
        String eventId = event.getEventId();
        if (eventId != null && !eventId.isBlank()) {
            synchronized (seenEventIds) {
                if (!seenEventIds.add(eventId)) {
                    return; // Idempotent deduplication for at-least-once RabbitMQ delivery
                }
                seenEventOrder.addLast(eventId);
                while (seenEventOrder.size() > MAX_SEEN_EVENT_IDS) {
                    String oldest = seenEventOrder.pollFirst();
                    if (oldest != null) {
                        seenEventIds.remove(oldest);
                    }
                }
            }
        }

        recentEvents.addFirst(event);
        while (recentEvents.size() > MAX_RECENT_EVENTS) {
            recentEvents.pollLast();
        }

        String trainNumber = event.getTrainNumber();
        if (trainNumber == null || trainNumber.isBlank()) {
            return;
        }
        String key = trainNumber.trim();
        String type = event.getEventType() != null ? event.getEventType().toUpperCase() : "";

        Deque<Instant> queue = bookingTimestamps.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (queue) {
            pruneOld(queue);
            if ("BOOKING_CREATED".equals(type) || "TATKAL_BOOKING_CREATED".equals(type)) {
                int weight = event.getSeatsBooked() != null && event.getSeatsBooked() > 0
                        ? Math.min(4, event.getSeatsBooked())
                        : 1;
                Instant now = Instant.now();
                for (int i = 0; i < weight; i++) {
                    queue.addLast(now);
                }
            } else if ("BOOKING_CANCELLED".equals(type) || "TATKAL_BOOKING_CANCELLED".equals(type)) {
                if (!queue.isEmpty()) {
                    queue.pollFirst();
                }
            }
        }
    }

    public int getRecentBookingVelocity(String trainNumber) {
        if (trainNumber == null || trainNumber.isBlank()) {
            return 0;
        }
        Deque<Instant> queue = bookingTimestamps.get(trainNumber.trim());
        if (queue == null) {
            return 0;
        }
        synchronized (queue) {
            pruneOld(queue);
            return queue.size();
        }
    }

    public Map<String, Integer> getAllTrainVelocities() {
        Map<String, Integer> result = new LinkedHashMap<>();
        for (Map.Entry<String, Deque<Instant>> entry : bookingTimestamps.entrySet()) {
            Deque<Instant> queue = entry.getValue();
            synchronized (queue) {
                pruneOld(queue);
                if (!queue.isEmpty()) {
                    result.put(entry.getKey(), queue.size());
                }
            }
        }
        return result;
    }

    public List<RailwayEvent> getRecentEvents() {
        return List.copyOf(recentEvents);
    }

    private void pruneOld(Deque<Instant> queue) {
        Instant cutoff = Instant.now().minusMillis(WINDOW_MILLIS);
        while (!queue.isEmpty() && queue.peekFirst().isBefore(cutoff)) {
            queue.pollFirst();
        }
    }
}
