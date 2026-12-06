package com.example.booking;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

class BookingServiceTest {

    private BookingService service;

    @BeforeEach
    void setUp() {
        service = new BookingService();
    }

    @Test
    void validBookingSucceeds() {
        OperationResult res = service.book("prov-1", "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z");
        assertTrue(res.ok());
        assertEquals("BOOKED", res.code());
        assertNotNull(res.appointment());
        assertEquals(Appointment.Status.BOOKED, res.appointment().status());
    }

    @Test
    void sameProviderOverlappingRejected() {
        OperationResult first = service.book("prov-1", "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z");
        assertTrue(first.ok());

        OperationResult overlapStart = service.book("prov-1", "2026-12-10T08:30:00Z", "2026-12-10T09:30:00Z");
        assertFalse(overlapStart.ok());
        assertEquals("CONFLICT", overlapStart.code());

        OperationResult inside = service.book("prov-1", "2026-12-10T09:15:00Z", "2026-12-10T09:45:00Z");
        assertFalse(inside.ok());
        assertEquals("CONFLICT", inside.code());

        OperationResult enveloping = service.book("prov-1", "2026-12-10T08:00:00Z", "2026-12-10T11:00:00Z");
        assertFalse(enveloping.ok());
        assertEquals("CONFLICT", enveloping.code());

        assertEquals(1, service.listAppointments("prov-1").size());
    }

    @Test
    void adjacentAppointmentsAllowed() {
        OperationResult first = service.book("prov-1", "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z");
        OperationResult second = service.book("prov-1", "2026-12-10T10:00:00Z", "2026-12-10T11:00:00Z");
        assertTrue(first.ok());
        assertTrue(second.ok());
        assertEquals(2, service.listAppointments("prov-1").size());
    }

    @Test
    void differentProvidersDoNotConflict() {
        OperationResult a = service.book("prov-1", "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z");
        OperationResult b = service.book("prov-2", "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z");
        assertTrue(a.ok());
        assertTrue(b.ok());
    }

    @Test
    void cancellationFreesSlotAndHandlesEdgeCases() {
        OperationResult booked = service.book("prov-1", "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z");
        String apptId = booked.appointment().appointmentId();

        OperationResult cancelOk = service.cancel(apptId);
        assertTrue(cancelOk.ok());
        assertEquals("CANCELLED", cancelOk.code());

        OperationResult rebooked = service.book("prov-1", "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z");
        assertTrue(rebooked.ok());

        OperationResult cancelAgain = service.cancel(apptId);
        assertFalse(cancelAgain.ok());
        assertEquals("ALREADY_CANCELLED", cancelAgain.code());

        OperationResult cancelMissing = service.cancel("non-existent-id");
        assertFalse(cancelMissing.ok());
        assertEquals("NOT_FOUND", cancelMissing.code());
    }

    @Test
    void invalidInputsRejectedWithoutStateChange() {
        String[][] badCases = {
                {"", "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z"},
                {null, "2026-12-10T09:00:00Z", "2026-12-10T10:00:00Z"},
                {"prov-1", "2026-12-10T10:00:00Z", "2026-12-10T10:00:00Z"},
                {"prov-1", "2026-12-10T11:00:00Z", "2026-12-10T10:00:00Z"},
                {"prov-1", "2026-12-10T09:00:00", "2026-12-10T10:00:00"},
                {"prov-1", "2026-12-10T09:00:00+05:30", "2026-12-10T10:00:00+05:30"},
                {"prov-1", "not-a-date", "2026-12-10T10:00:00Z"}
        };

        for (String[] c : badCases) {
            OperationResult res = service.book(c[0], c[1], c[2]);
            assertFalse(res.ok());
        }

        assertEquals(0, service.listAppointments(null).size());
    }

    @Test
    void concurrentConflictingBookingsOnlyOneSucceeds() throws Exception {
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Callable<Boolean>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                tasks.add(() -> service.book("prov-1", "2026-12-10T14:00:00Z", "2026-12-10T15:00:00Z").ok());
            }

            List<Future<Boolean>> futures = pool.invokeAll(tasks);
            long succeeded = 0;
            for (Future<Boolean> f : futures) {
                if (f.get()) {
                    succeeded++;
                }
            }
            assertEquals(1, succeeded);
        } finally {
            pool.shutdown();
        }
    }
}
