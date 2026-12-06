package com.example.booking;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

public class BookingService {

    private final ReentrantLock lock = new ReentrantLock();
    private final Map<String, Appointment> appointments = new HashMap<>();
    private final Map<String, List<String>> byProvider = new HashMap<>();

    public OperationResult book(String providerId, String startUtcStr, String endUtcStr) {
        if (providerId == null || providerId.trim().isEmpty()) {
            return OperationResult.failure("INVALID_INPUT", "providerId is required.");
        }

        Instant startUtc = parseUtcInstant(startUtcStr);
        Instant endUtc = parseUtcInstant(endUtcStr);
        if (startUtc == null || endUtc == null) {
            return OperationResult.failure(
                    "INVALID_TIMESTAMP",
                    "startUtc and endUtc must be valid UTC ISO-8601 timestamps ending in Z (e.g., 2026-12-10T09:00:00Z)."
            );
        }

        if (!startUtc.isBefore(endUtc)) {
            return OperationResult.failure(
                    "INVALID_DURATION",
                    "endUtc must be strictly later than startUtc."
            );
        }

        String cleanProvider = providerId.trim();

        lock.lock();
        try {
            List<String> existingIds = byProvider.getOrDefault(cleanProvider, List.of());
            for (String apptId : existingIds) {
                Appointment existing = appointments.get(apptId);
                if (existing == null || existing.status() != Appointment.Status.BOOKED) {
                    continue;
                }
                // Two intervals [s1, e1) and [s2, e2) overlap iff s1 < e2 and s2 < e1.
                // Adjacent intervals (e1 == s2 or e2 == s1) are allowed.
                if (startUtc.isBefore(existing.endUtc()) && existing.startUtc().isBefore(endUtc)) {
                    return OperationResult.failure(
                            "CONFLICT",
                            "Provider '" + cleanProvider + "' already has an active appointment overlapping this window.",
                            existing
                    );
                }
            }

            Appointment appt = new Appointment(
                    UUID.randomUUID().toString(),
                    cleanProvider,
                    startUtc,
                    endUtc,
                    Appointment.Status.BOOKED
            );
            appointments.put(appt.appointmentId(), appt);
            byProvider.computeIfAbsent(cleanProvider, k -> new ArrayList<>()).add(appt.appointmentId());
            return OperationResult.success("BOOKED", "Appointment booked.", appt);
        } finally {
            lock.unlock();
        }
    }

    public OperationResult cancel(String appointmentId) {
        if (appointmentId == null || appointmentId.trim().isEmpty()) {
            return OperationResult.failure("INVALID_INPUT", "appointmentId is required.");
        }

        String cleanId = appointmentId.trim();

        lock.lock();
        try {
            Appointment existing = appointments.get(cleanId);
            if (existing == null) {
                return OperationResult.failure("NOT_FOUND", "Appointment '" + cleanId + "' not found.");
            }
            if (existing.status() == Appointment.Status.CANCELLED) {
                return OperationResult.failure(
                        "ALREADY_CANCELLED",
                        "Appointment '" + cleanId + "' is already cancelled.",
                        existing
                );
            }

            Appointment cancelled = new Appointment(
                    existing.appointmentId(),
                    existing.providerId(),
                    existing.startUtc(),
                    existing.endUtc(),
                    Appointment.Status.CANCELLED
            );
            appointments.put(cleanId, cancelled);
            return OperationResult.success("CANCELLED", "Appointment cancelled.", cancelled);
        } finally {
            lock.unlock();
        }
    }

    public List<Appointment> listAppointments(String providerId) {
        lock.lock();
        try {
            if (providerId == null) {
                return List.copyOf(appointments.values());
            }
            List<String> ids = byProvider.getOrDefault(providerId.trim(), List.of());
            List<Appointment> result = new ArrayList<>(ids.size());
            for (String id : ids) {
                Appointment appt = appointments.get(id);
                if (appt != null) {
                    result.add(appt);
                }
            }
            return List.copyOf(result);
        } finally {
            lock.unlock();
        }
    }

    private static Instant parseUtcInstant(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (!trimmed.endsWith("Z")) {
            return null;
        }
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }
}
