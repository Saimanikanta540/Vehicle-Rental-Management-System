# MySQL logical design

Use only the existing MySQL 8.0.40 server on localhost:3306. Each business app owns a separate schema and migration history. Integration tests use separate MySQL schemas on the same server. Use versioned Flyway migrations and Hibernate validate. The classroom verification uses root via environment variables. Use restricted runtime accounts before deployment. Never include credentials in source.

## Phase 5.3 notification inbox

Notification V1 creates notifications in notification_db. The CHAR(36) event_id unique key also acts as the consumer inbox. A duplicate insert leaves message, timestamps and owner unchanged. Each producer supplies event IDs globally. No additional inbox or outbox is needed. Store occurredAt as UTC created_at at microsecond precision, and set read_at with UTC_TIMESTAMP(6) only where the ID and owner match and read_at is null. The authenticated user ID and booking ID are opaque references. See [setup and queries](../README.md#notification-setup).

## Phase 5.2 time and identity

Booking and Payment store UTC values in MySQL DATETIME(6). Both use `hibernate.type.java_time_use_direct_jdbc=true` for LocalDateTime. The previous JDBC UTC calendar conversion shifted the database clock forward by 5 hours 30 minutes on the local JVM. Keep UTC_TIMESTAMP(6) for deadline checks and apply UTC exactly once when exposing an instant. The correction required no row rewrites.

The unique payments.booking_id selects the payment for both GET endpoints. After checking ownership, Payment uses payments.payment_id for invoices.payment_id and reversals.payment_id. Booking and payment sequences are independent.

## Dictionary

IDs are BIGINT, primary IDs auto-increment unless supplied. V(n) means VARCHAR(n), money DECIMAL(10,2), currency CHAR(3), times UTC DATETIME(6), dates DATE, versions BIGINT starting at zero. Required unless marked ?. U means unique. Use utf8mb4, normalized keys, strict checks on enums, positive rates and amounts, and reject overflow. References across owners are opaque IDs. Only local relationships use foreign keys with restrictive deletion.

| Owner and table | Columns and constraints | Secondary access |
|---|---|---|
|auth_db.accounts|user_id PK, email V(100) U normalized, password_hash V(255), role V(20), enabled BOOLEAN, version, created_at, registration_key V(36) U, pending_name V(100), pending_phone V(15), profile_status V(12)|role + enabled, profile_status + user_id|
|user_db.profiles|user_id supplied PK, name V(100), phone V(15), version, updated_at|primary lookup|
|vehicle_db.vehicles|vehicle_id PK, vehicle_name V(100), vehicle_type V(50), registration_number V(30) U normalized, price_per_day, currency, availability_status V(30), version, retired_at?|status + type + price + ID|
|vehicle_db.fleet_changes|operation_id UUID PK, vehicle_id FK, expected_version, resulting_version?, state V(20), payload JSON, updated_at|state + updated_at|
|vehicle_db.last_returns|vehicle_id PK/FK, booking_id, returned_at|latest return per vehicle|
|booking_db.gate_operations|operation_id UUID PK, vehicle_id FK to gate, expected_version, resulting_version?, state V(20), updated_at|vehicle_id + updated_at|
|booking_db.vehicle_gates|vehicle_id supplied PK, fleet_version, freeze_token UUID?, blocked BOOLEAN|freeze_token U|
|booking_db.bookings|booking_id PK, customer_id, vehicle_id FK to local gate, pickup_date, return_date, daily_rate, currency, total_amount, booking_status V(30), expires_at, payment_id? U, reason V(80)?, created_at, version|vehicle_id + status + pickup_date + return_date, customer_id + created_at, status + expires_at|
|booking_db.handovers|booking_id PK/FK, pickup_staff_id, picked_up_at, pickup_notes V(500)?, return_staff_id?, returned_at?, return_notes V(500)?|returned_at|
|booking_db.feedback|booking_id PK/FK, rating TINYINT 1–5, comment V(500)?, created_at|one per returned rental|
|payment_db.payments|payment_id PK, booking_id U, customer_id, amount, currency, payment_method V(30), payment_status V(30), provider_ref V(100)? U, transaction_date, updated_at, version|customer_id + transaction_date, payment_status + updated_at|
|payment_db.invoices|invoice_id PK, payment_id U FK, invoice_number V(40) U, issued_at, amount, currency|immutable original|
|payment_db.reversals|payment_id PK/FK, state V(30), refund_ref V(100)? U, updated_at|state + updated_at|
|notification_db.notifications|notification_id PK, user_id, booking_id, message V(500), notification_type V(50), event_id UUID U, created_at, read_at?|user_id + created_at + notification_id, user_id + read_at + created_at + notification_id|

Use CHAR(36) for UUIDs. Monetary columns are exact decimal throughout. Derive rental days from return minus pickup and enforce positive duration and matching total. Check paired return time and actor, return no earlier than pickup. Retire vehicles without erasing past references. Historical totals never use current rates.

## Local relationships

```mermaid
erDiagram
 VEHICLES ||--o{ FLEET_CHANGES : changes
 VEHICLE_GATES ||--o{ BOOKINGS : serializes
 BOOKINGS ||--o| HANDOVERS : records
 BOOKINGS ||--o| FEEDBACK : receives
 PAYMENTS ||--o| INVOICES : issues
 PAYMENTS ||--o| REVERSALS : compensates
```

Accounts map to profiles by user_id, to bookings and payments by customer_id and to notifications by user_id. Vehicle maps to a gate by vehicle_id. Booking maps to at most one payment and many notices by booking_id. Validate these links by API or event, never cross-schema joins.

## Phase 4 migration

Booking V1 creates bookings, vehicle_gates, gate_operations and request_keys. The booking row also stores checked days, updated_at and optional cancelled_at. Booking V2 adds unique nullable payment_id, booking_payments (one outcome and refund state per payment ID), outbox and inbox. Payment V1 adds payments, invoices, reversals, request_keys, outbox and inbox. transaction_date is creation time. failure_code records a decline, correlation_id ties settlement to the request and checked_at schedules reconciliation. The simulator needs no external settlement table. The unique booking_id covers definitive failures too (Q5). A payment row lock and the reversal primary key serialize refunds. Both outboxes add a unique sequence_no for topic/key ordering. Both request stores retain the original JSON response for replay. Booking V3 maps handovers as a secondary table with one row per picked-up booking. The local booking_id primary key references bookings. Pickup stores pickup_staff_id, picked_up_at and optional pickup_notes. Return adds return_staff_id, returned_at and optional return_notes. Both times are UTC DATETIME(6), ordered by a check constraint. Each note allows 500 characters. Existing bookings need no backfill. Vehicle V2 adds the consumer inbox keyed by consumer and event_id alongside V1 last_returns. Booking V4 adds feedback as an optional secondary table with a local booking_id PK/FK, checked TINYINT rating, optional comment and UTC DATETIME(6) created_at. The booking row lock serializes submissions. The primary key enforces one entry per booking. Existing rows need no backfill. The summary groups by effective status over the indexed pickup_date range. VehicleService uses its existing fleet_changes table. The gate starts at the first observed actual vehicle version, including pre-existing inventory.

The idempotency primary key uses JWT subject, operation (create or cancel/ID) and UUID. A no-op duplicate update serializes retries. A SHA-256 digest of the parsed request, original HTTP status, resource ID and response JSON commit with the reservation. A replay may show the original pending state after expiry. GET returns the current state. All stored timestamps are UTC.

## Allocation invariant

Use READ COMMITTED. Upsert the gate if absent and lock its PK FOR UPDATE before reading reservations, even when there are none. Under that lock reject a frozen, blocked or stale fleet snapshot. Expire due holds. A conflict exists for the same vehicle when existing pickup < requested return AND existing return > requested pickup for live PENDING_PAYMENT, CONFIRMED or PICKED_UP rentals. Treat overdue unreturned rentals as open-ended. Check and insert in one transaction. All allocation writers take locks in gate then booking order. Retry deadlocks with bounded jitter and the same key. The index accelerates this check but does not enforce exclusion.

## Reusable private tables

Auth V2 adds profile_status default PENDING for existing and future accounts. The account commits before the REST call. Only a 204 acknowledgement allows a conditional PENDING to CREATED transition. The original registration name and phone stay in Auth for idempotent registration comparisons with the unique request UUID and BCrypt verification. They are never used as the editable profile after creation. UserService owns the current values. No password or hash goes to user_db.

User V1 uses the Auth ID directly. An atomic MySQL insert with a no-op duplicate-key update preserves edited values and version even if the first acknowledgement was lost. A JPA version field protects subsequent edits. Each service migrates only its own schema.

- Publishers store outbox(event_id UUID PK, topic, partition_key, envelope JSON, created_at, published_at?, attempts, next_attempt_at). Index unpublished due records. Booking and Payment consumers store inbox(consumer, event_id, processed_at) with composite PK.
- Mutation owners store request_keys(actor, operation, key, body_digest, resource_id?, result_status, created_at) with composite actor/operation/key PK. Store a keyed digest for sensitive bodies, never passwords or bearer tokens. Retain through retry windows. Payment uniqueness survives pruning.
- Record privileged actions and state transitions in local audit_log(id PK, actor, action, target, previous_state?, new_state?, correlation_id, occurred_at). Index target and time. Restrict export and retention.
