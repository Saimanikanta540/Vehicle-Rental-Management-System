# Kafka contracts

Phase 4 persists booking snapshots and guarded transitions only. Phase 5 must add a transactional outbox for BookingCreated, BookingCancelled and BookingExpired, inbox deduplication, verified payment transitions and reconciliation before enabling messaging. Phase 4 rows have no corresponding event records. Never infer successful payment from an existing hold.

Use Spring for Apache Kafka with typed DTOs, UTF-8 JSON and explicit event type allowlists. The broker stores partitioned records. Producers publish through local outboxes and each subscribing service uses a separate durable consumer group per topic, shared by its replicas. Delivery is at least once. Notification processing never blocks checkout.

## Version 1 envelope

```json
{
  "eventId":"08650390-0e73-4394-8d32-ff0488f88921",
  "eventType":"PaymentSuccessful",
  "schemaVersion":1,
  "occurredAt":"2027-12-01T10:02:00Z",
  "producer":"payment-service",
  "correlationId":"85940a66-e3d9-41a2-8e2d-c3b42860fac9",
  "aggregateVersion":1,
  "data":{"bookingId":"42","customerId":"7","paymentId":"91","amount":"7500.00","currency":"INR"}
}
```

All fields required. eventId is immutable across retries. correlationId follows the initiating request. aggregateVersion is the emitting entity's monotonically increasing version, scoped to that entity. Use REST scalar formats. Add optional fields compatibly. For breaking changes introduce a new major topic suffix, dual publish with stable logical IDs, migrate consumers and retire old readers after lag drains.

## Routing and payloads

Booking publishes booking-events, Payment publishes payment-events, both keyed by bookingId. B means bookingId, customerId, vehicleId. P means bookingId, customerId, paymentId, amount, currency. The four PDF event names are preserved. + denotes a proposal.

| Topic and type | Required data | Consumer and effect |
|---|---|---|
|booking-events BookingCreated|B, pickupDate, returnDate, totalAmount, currency, expiresAt|Notification records a payment-due notice only|
|payment-events PaymentSuccessful|P|Booking validates and confirms or compensates. Notification records payment receipt only|
|booking-events BookingCancelled|B, reasonCode|Notification records cancellation|
|booking-events VehicleReturned|B, returnedAt|Vehicle records last return without changing maintenance or retirement. Notification records return|
|+ booking-events BookingConfirmed|B, paymentId, pickupDate, returnDate|Notification sends final reservation confirmation|
|+ booking-events BookingExpired|B, expiresAt|Notification records expiry|
|+ payment-events PaymentFailed|P, reasonCode|Booking releases pending hold. Notification records failure|
|+ refund-requests RefundRequested|P, reasonCode|Booking publishes keyed by paymentId. Payment deduplicates and reverses captured funds|
|+ payment-events PaymentRefunded|P, refundedAt|Notification records reversal|

Phase 3.2 uses synchronous REST and a persistent pending status for profile creation. No Kafka account event is published or consumed.

## Delivery and recovery

1. Save state and immutable outbox entry in the same local transaction. A relay claims due rows, preserves per-key order, waits for broker acknowledgements from all in-sync replicas and only then marks published. Use producer idempotence. A crash between acknowledgement and marking can duplicate delivery.
2. Consumers validate schema and producer permissions. Insert inbox ID and perform local changes including any new outbox writes in one transaction. Commit offsets after commit. Ignore known IDs and enforce business uniqueness even for different IDs. Route external side effects through durable work records with provider idempotency.
3. Retry transient consumer failures after 1, 5 and 30 seconds on the partition. Send permanent or exhausted records to the source topic with suffix .DLT with original ID, partition, offset and sanitized error. Confirm durable dead-letter publication before advancing. Alert on lag, oldest outbox age, dead letters and unresolved charges. Keep failed outbox rows for retry.
4. No cross-topic ordering guarantee. Guard Booking transitions against current state and deadline. Never infer confirmation from receipt. Order inbox display by occurredAt and link notices to current booking state. Ignore stale returns using returnedAt. Reconcile missing profile and payment outcomes against source owners. After repair replay with original IDs through restricted operations, verify final state and audit the replay.
5. Restrict topic and group permissions per table, encrypt broker traffic and isolate dead letters containing personal data. Agree retention before deployment. Keep dedupe history at least as long as possible replay.
