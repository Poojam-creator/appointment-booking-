package com.example.booking;

import java.time.Instant;

public record Appointment(
        String appointmentId,
        String providerId,
        Instant startUtc,
        Instant endUtc,
        Status status
) {
    public enum Status {
        BOOKED,
        CANCELLED
    }
}
