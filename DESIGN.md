# Design Specification: Conflict-Safe Booking & Cancellation Slice

## 1. Service Boundary
`BookingService` exposes three operations over an in-memory store:
- `book(String providerId, String startUtcStr, String endUtcStr) -> OperationResult`
- `cancel(String appointmentId) -> OperationResult`
- `listAppointments(String providerId) -> List<Appointment>`

No HTTP layer, CLI runner, authentication, or external persistence is included in this slice.

## 2. Data & Result Model
- `Appointment` (Java `record`): `appointmentId` (UUID string), `providerId` (non-empty string), `startUtc` (`java.time.Instant`), `endUtc` (`java.time.Instant`), `status` (`Status.BOOKED` or `Status.CANCELLED`).
- `OperationResult` (Java `record`): `ok` (`boolean`), `code` (`String`: `BOOKED`, `CONFLICT`, `CANCELLED`, `ALREADY_CANCELLED`, `NOT_FOUND`, `INVALID_TIMESTAMP`, `INVALID_DURATION`, `INVALID_INPUT`), `message` (`String`), and `appointment` (nullable `Appointment`).

## 3. Booking Invariant & Overlap Logic
- Requires `startUtc.isBefore(endUtc)` in UTC.
- Filters stored appointments by `providerId` and `status == Status.BOOKED`.
- Rejects overlap when `startUtc.isBefore(existing.endUtc()) && existing.startUtc().isBefore(endUtc)`.
- Allows back-to-back bookings where `existing.endUtc().equals(startUtc)` or `endUtc.equals(existing.startUtc())`.

## 4. Concurrency & Persistence Approach
- Uses an in-memory `HashMap<String, Appointment>` keyed by `appointmentId` plus a `Map<String, List<String>>` provider index, guarded by a `ReentrantLock`.
- Input validation runs before acquiring the lock; check-and-insert in `book` and state update in `cancel` execute inside `lock.lock() ... finally { lock.unlock(); }` so concurrent conflicting bookings for the same provider serialize cleanly (only one succeeds).
- Tradeoff: Chosen for zero external dependencies and deterministic JUnit tests; does not survive JVM restarts or coordinate across multiple processes.
