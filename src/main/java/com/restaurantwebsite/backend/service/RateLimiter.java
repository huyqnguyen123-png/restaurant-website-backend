package com.restaurantwebsite.backend.service;

import com.restaurantwebsite.backend.exception.TooManyRequestsException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// Limits how often one visitor (IP address) can place pickup orders or
// reservations, so a bot or a prank can't flood the POS app with fake
// orders. Normal customers never get near the limit.
//
// Kept in memory: fine for the single backend instance; the counters
// simply start over after a restart.
@Service
@Slf4j
public class RateLimiter {

    static final String MESSAGE =
            "Zu viele Anfragen – bitte versuchen Sie es in ein paar Minuten erneut oder rufen Sie uns an. "
                    + "/ Too many requests – please try again in a few minutes or call us.";

    private final int maxRequests;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    @Autowired
    public RateLimiter(@Value("${ratelimit.max-requests:5}") int maxRequests,
                       @Value("${ratelimit.window-minutes:10}") int windowMinutes) {
        this(maxRequests, Duration.ofMinutes(windowMinutes), Clock.systemUTC());
    }

    RateLimiter(int maxRequests, Duration window, Clock clock) {
        this.maxRequests = maxRequests;
        this.window = window;
        this.clock = clock;
    }

    // Throws TooManyRequestsException (HTTP 429) once this visitor has
    // already placed maxRequests of this kind within the window. Only
    // successful submissions count (see record), so a customer who picks
    // an invalid time a few times isn't locked out.
    public void check(String action, HttpServletRequest request) {
        String key = key(action, request);
        long windowStart = clock.millis() - window.toMillis();

        Deque<Long> timestamps = hits.get(key);
        if (timestamps == null) {
            return;
        }
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= windowStart) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                long retryAfterSeconds = Math.max(1, (timestamps.peekFirst() - windowStart) / 1000);
                log.warn("Rate limit hit for {} ({} requests in {} min)", key, timestamps.size(), window.toMinutes());
                throw new TooManyRequestsException(MESSAGE, retryAfterSeconds);
            }
        }
    }

    // Counts one successful submission for this visitor.
    public void record(String action, HttpServletRequest request) {
        Deque<Long> timestamps = hits.computeIfAbsent(key(action, request), k -> new ArrayDeque<>());
        synchronized (timestamps) {
            timestamps.addLast(clock.millis());
        }
    }

    private static String key(String action, HttpServletRequest request) {
        return action + ":" + clientIp(request);
    }

    // Railway's proxy passes the visitor's address in these headers;
    // getRemoteAddr() would only be the proxy itself.
    static String clientIp(HttpServletRequest request) {
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    // Drops visitors with no recent requests so the map doesn't keep growing.
    @Scheduled(fixedDelay = 600_000)
    public void cleanUp() {
        long windowStart = clock.millis() - window.toMillis();
        hits.entrySet().removeIf(entry -> {
            Deque<Long> timestamps = entry.getValue();
            synchronized (timestamps) {
                return timestamps.isEmpty() || timestamps.peekLast() <= windowStart;
            }
        });
    }
}
