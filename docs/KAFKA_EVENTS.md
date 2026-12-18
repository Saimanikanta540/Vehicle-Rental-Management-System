# Kafka contracts

## Phase 5.3 notification consumers

|Source|Consumer group|Dead-letter topic|
|---|---|---|
|booking-events|notification-service-bookings-v1|booking-events.notification.DLT|
|payment-events|notification-service-payments-v1|payment-events.notification.DLT|

Provision the topics explicitly using the [Kafka CLI](../README.md#local-kafka). Automatic creation is disabled. New groups start at the earliest retained offsets. Existing groups resume committed positions. No manual resets, synthetic history or cross-schema backfills. Events that expired from broker retention cannot be reconstructed by this service.

The two listeners validate the v1 envelope, declared producer, bookingId record key, aggregate identity, version and required data below. customerId becomes user_id. The event name becomes notification_type and occurredAt becomes created_at. PaymentSuccessful is a receipt only. BookingConfirmed alone communicates final confirmation. A delayed BookingCreated describes the original payment deadline. Always check Booking for the latest state. BookingService now produces VehicleReturned.

## Return delivery

The RETURNED transition and v1 booking-events outbox row commit together. The relay publishes after commit using the decimal bookingId as key and the updated booking version as aggregateVersion. Data contains bookingId, customerId, vehicleId and the actual UTC returnedAt. An outage leaves the event pending for retry. No pickup event is needed.

Notification uses its existing event deduplication. Vehicle's independent vehicle-service-returns-v1 group ignores other known booking events and commits an inbox entry with the last_returns update. Only newer returns replace the most recent timestamp. No fleet status is written. Vehicle uses booking-events.DLT for failed delivery, separate from Notification's dead letters.

The unique event_id on notifications deduplicates concurrent inserts and replay without a second inbox table. A record is acknowledged after the repository transaction commits. Temporary failures retry after 1, 5 and 30 seconds. Invalid inputs go directly to the service-specific dead-letter topic. Wait for broker acknowledgement of the sanitized ID, source topic, partition, offset and error before advancing. Notification emits no business events and needs no outbox. Automated broker checks use only test-phase53-events and test-phase53-events.notification.DLT.

## Phase 5.2 runtime

**Local recovery verified.** While Kafka was offline, Payment committed payment 2 for booking 4 (INR 7,500.00) and retained an unpublished PaymentSuccessful event. After broker restart, the relay published it and Booking confirmed automatically. The payment-events record key was defined by booking 4 and the aggregate by payment 2. The exercise verified recovery within the hold. Late compensation, consumer offset recovery and dead-letter replay remain separate [test cases](TESTING_STRATEGY.md#phase-52-payment-checks).

See [topic setup](../README.md#local-kafka). Booking consumes payment-events as `booking-service-payments-v1`. Payment consumes refund-requests as `payment-service-refunds-v1`. Consumers start at earliest without a committed offset. Booking also records PaymentRefunded in booking_payments. Notification now uses the independent groups above. Older Phase 4 rows have no creation events. Do not backfill payments.

Each relay polls once per second. READ COMMITTED and FOR UPDATE SKIP LOCKED protect a pending row across the bounded, acknowledged send. An earlier unsent row blocks its topic/key siblings, even during five-second retry delays. A rollback or interrupted send leaves the same stored envelope available. This is at-least-once delivery. A consumer transaction claims the group/event ID and updates business records before the listener returns and RECORD acknowledgement advances. A duplicate payment ID cannot repeat confirmation, and only a higher refund version advances the recorded outcome. BookingCreated starts at booking version 0. RefundRequested uses the triggering booking version. Payment settlement starts at version 1 and reversal advances to 2. Use the original request key as correlationId, propagate it through reactions and generate a fresh UUID for timer expiry.

Booking and Payment use payment-events.DLT and refund-requests.DLT respectively. After validation failure or exhausted retries the handler sends a sanitized diagnostic, waiting for acknowledgement. Missing or corrupt IDs use unknown. Inspect the source partition and offset before retention expires. Repair and controlled replay are operator tasks. No automated DLT replay or monitoring dashboard exists. Producer names are checked but are not authenticated on the plaintext classroom broker. Use dev-smoke-test for CLI smoke checks and test-phase52-events for Payment relay tests.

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
  "aggregateId":"91",
  "aggregateVersion":1,
  "data":{"bookingId":"42","customerId":"7","paymentId":"91","amount":"7500.00","currency":"INR"}
}
```

All fields are required. Generate a unique UUID eventId once and preserve it across retries. eventType names a row below. schemaVersion is the event contract version. occurredAt is the UTC event timestamp and producer is the originating service name. correlationId is the initiating request UUID. aggregateId and aggregateVersion identify the emitting entity and its monotonically increasing version. For booking-service events use bookingId as aggregateId, including RefundRequested. For payment-service events use paymentId. The partition key travels as the Kafka record key, separate from the JSON. It can differ from aggregateId. Use REST scalar formats. Add optional fields compatibly. For breaking changes introduce a new major topic suffix, dual publish with stable logical IDs, migrate consumers and retire old readers after lag drains.

## Routing and payloads

After the local Docker storage migration, the Kafka CLI confirmed unchanged topic IDs for `booking-events`, `payment-events`, `refund-requests` and `dev-smoke-test`. All nine business partitions still had end offset zero. The one-partition smoke topic retained its original record at offset zero. The smoke topic is for local checks only and has no business event contract.

Use three partitions and one replica per business topic on the development broker. Encode the key as a UTF-8 decimal ID string. The broker preserves append order within a single partition. Keep keys and partition counts stable. A shared bookingId across topics cannot impose cross-topic order. Notifications consume existing lifecycle topics.

| Topic | Producer | Record key |
|---|---|---|
| booking-events | booking-service | bookingId |
| payment-events | payment-service | bookingId |
| refund-requests | booking-service | paymentId |

B means bookingId, customerId, vehicleId. P means bookingId, customerId, paymentId, amount, currency. The four PDF event names are preserved. + denotes a proposal.

| Topic and type | Required data | Consumer and effect |
|---|---|---|
|booking-events BookingCreated|B, pickupDate, returnDate, totalAmount, currency, expiresAt|Notification records a payment-due notice only|
|payment-events PaymentSuccessful|P|Booking validates and confirms or compensates. Notification records payment receipt only|
|booking-events BookingCancelled|B, reasonCode|Notification records cancellation|
|booking-events VehicleReturned|B, returnedAt|Vehicle records last return without changing maintenance or retirement. Notification records return|
|+ booking-events BookingConfirmed|B, paymentId, pickupDate, returnDate|Notification records final reservation confirmation|
|+ booking-events BookingExpired|B, expiresAt|Notification records expiry|
|+ payment-events PaymentFailed|P, reasonCode|Booking releases pending hold. Notification records failure|
|+ refund-requests RefundRequested|P, reasonCode|Booking publishes keyed by paymentId. Payment deduplicates and reverses captured funds|
|+ payment-events PaymentRefunded|P, refundedAt|Booking reconciles refund state. Notification records reversal|

Phase 3.2 uses synchronous REST and a persistent pending status for profile creation. No Kafka account event is published or consumed.

## Delivery and recovery

1. Save state and immutable outbox entry in the same local transaction. A relay claims due rows, preserves per-key order, waits for broker acknowledgements from all in-sync replicas and only then marks published. Use producer idempotence. A crash between acknowledgement and marking can duplicate delivery.
2. Consumers validate schema and producer permissions. Record the event ID (on the notice for Notification) and perform local changes including any new outbox writes in one transaction. Commit offsets after commit. Ignore known IDs and enforce business uniqueness even for different IDs. Route external side effects through durable work records with provider idempotency.
3. Provision retry handling and dead-letter topics only with the relevant consumers. Retry transient consumer failures after 1, 5 and 30 seconds on the partition. Send permanent or exhausted records to the source topic with suffix .DLT with original ID, partition, offset and sanitized error. Confirm durable dead-letter publication before advancing. Alert on lag, oldest outbox age, dead letters and unresolved charges. Keep failed outbox rows for retry.
4. No cross-topic ordering guarantee. Guard Booking transitions against current state and deadline. Never infer confirmation from receipt. Order inbox display by occurredAt and link notices to current booking state. Ignore stale returns using returnedAt. Reconcile missing profile and payment outcomes against source owners. After repair replay with original IDs through restricted operations, verify final state and audit the replay.
5. Restrict topic and group permissions per table, encrypt broker traffic and isolate dead letters containing personal data. Agree retention before deployment. Keep dedupe history at least as long as possible replay.
