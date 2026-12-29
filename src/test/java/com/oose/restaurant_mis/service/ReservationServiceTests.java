package com.oose.restaurant_mis.service;

import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;

import static org.junit.jupiter.api.Assertions.*;

class ReservationServiceTests {
    private final ReservationService service = new ReservationService();
    private final LocalDate monday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
    private final LocalDate sunday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.SUNDAY));

    private void assertRejected(LocalDateTime time, Integer guests, String note) {
        assertThrows(IllegalArgumentException.class, () -> service.validateSlot(time, guests, note));
    }

    @Test
    void acceptsOnlyOpeningHours() {
        service.validateSlot(monday.atTime(10, 0), 2, null);
        service.validateSlot(monday.atTime(21, 59), 50, "");
        service.validateSlot(sunday.atTime(9, 0), 1, null);
        service.validateSlot(sunday.atTime(22, 30), 1, null);
        assertRejected(monday.atTime(9, 30), 2, null);
        assertRejected(monday.atTime(22, 0), 2, null);
        assertRejected(sunday.atTime(23, 0), 2, null);
    }

    @Test
    void rejectsPastTimeWrongGuestCountAndLongNote() {
        assertRejected(LocalDateTime.now().plusMinutes(30), 2, null);
        assertRejected(monday.atTime(12, 0).minusYears(1), 2, null);
        assertRejected(monday.atTime(12, 0), 0, null);
        assertRejected(monday.atTime(12, 0), 51, null);
        assertRejected(monday.atTime(12, 0), null, null);
        assertRejected(monday.atTime(12, 0), 2, "x".repeat(256));
    }
}
