# Appointment Booking & Cancellation Service Slice (Java)

Bounded Java service slice implementing conflict-safe appointment booking and cancellation with UTC timestamps (`java.time.Instant`) and an in-memory store.

## Scope & Boundaries
- **Included:** `book`, `cancel`, and `listAppointments` operations, strict UTC ISO-8601 timestamp parsing, provider-scoped overlap prevention, back-to-back slot support, cancellation rebooking, input validation, and `ReentrantLock` thread safety.
- **Excluded:** UI/frontend, authentication, notifications, recurring availability, external calendar sync, and external databases/message brokers.

## Setup & Run Instructions
- **Prerequisites:** Java 21+ (tested with JDK 25.0.3) and Apache Maven 3.9+.

Run the automated JUnit 5 test suite:
```bash
mvn test
```

## Booking Invariant & Assumptions
- **Booking invariant:** For a single `providerId`, no two active (`BOOKED`) intervals `[startUtc, endUtc)` may overlap. Overlap holds if and only if `newStart < existingEnd` and `existingStart < newEnd`.
- **Half-open interval semantics:** End timestamps are exclusive (`existingEnd.equals(newStart)` is allowed as an adjacent/back-to-back appointment).
- **UTC only:** Input strings must strictly parse as UTC `Instant` strings ending in `Z`. Naive timestamps and non-UTC offsets are rejected without mutating stored state.
- **Cancellation behavior:** Cancelling a `BOOKED` appointment updates its status to `CANCELLED` so its interval no longer blocks new bookings. Cancelling an unknown or already-cancelled ID returns a structured failure (`NOT_FOUND` or `ALREADY_CANCELLED`) without throwing an exception.
- **Validation atomicity:** Invalid IDs, bad timestamps, or non-positive durations (`!start.isBefore(end)`) return before acquiring/mutating stored state.

## Limitations & Follow-Up Risks
- **In-memory only:** All state lives in RAM (`HashMap`) and resets when the JVM exits.
- **Single-JVM lock:** `ReentrantLock` protects threads within one JVM process only; multi-instance deployments would require database transactions/exclusion constraints or distributed coordination.
- **Linear scan per provider:** Overlap checks scan appointments for a provider, which is sufficient for bounded test workloads but should use interval indexing or database range constraints at scale.
