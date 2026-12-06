package com.example.booking;

import java.util.Optional;

public record OperationResult(
        boolean ok,
        String code,
        String message,
        Appointment appointment
) {
    public static OperationResult success(String code, String message, Appointment appointment) {
        return new OperationResult(true, code, message, appointment);
    }

    public static OperationResult failure(String code, String message) {
        return new OperationResult(false, code, message, null);
    }

    public static OperationResult failure(String code, String message, Appointment appointment) {
        return new OperationResult(false, code, message, appointment);
    }

    public Optional<Appointment> appointmentOpt() {
        return Optional.ofNullable(appointment);
    }
}
