package com.oose.restaurant_mis.service.ai;

import org.junit.jupiter.api.Test;

import java.time.*;

import static org.junit.jupiter.api.Assertions.*;

class AiRateLimiterTests {
    private Instant now = Instant.parse("2026-12-30T05:00:00Z");
    private final AiRateLimiter limiter = new AiRateLimiter(3, new Clock() {
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    });

    @Test
    void limitsEachSessionPerMinute() {
        for (int i = 0; i < 10; i++) limiter.checkSession("a");
        assertThrows(AiException.class, () -> limiter.checkSession("a"));
        limiter.checkSession("b");
        now = now.plusSeconds(60);
        limiter.checkSession("a");
    }

    @Test
    void limitsGeminiRequestsPerDay() {
        for (int i = 0; i < 3; i++) limiter.countGeminiRequest();
        assertThrows(AiException.class, limiter::countGeminiRequest);
        now = now.plus(Duration.ofDays(1));
        limiter.countGeminiRequest();
    }
}
