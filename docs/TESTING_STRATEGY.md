# Verification strategy

Each service first passes wrapper verification with JUnit and Mockito for domain rules, controller/security tests and isolated integration tests using disposable MySQL and Kafka where applicable. Avoid substituting an in-memory database for locking tests. Use fixed clocks and synthetic accounts. Use Postman exclusively for manual REST checks against [API contracts](API_CONTRACTS.md) and validate event examples against producer and consumer fixtures. Run Postman collections and browser UI flows only after component checks.

## Required demonstration matrix (p. 34)

Use Hyundai Creta, SUV, AP39AB1234, AVAILABLE, INR 2,500 per day. Set a test clock before 10 December in the fixture year. Reset or isolate scenarios that consume the same inventory.

| Case | Action | Expected evidence |
|---|---|---|
|T01 F1/F2|Register customer through React|201, hashed credential, matching profile eventually readable|
|T02 F1|Login with correct email and password|200, verifiable JWT with subject and CUSTOMER|
|T03 F1|Wrong password|401, no token or account disclosure|
|T04 F3|Admin adds sample vehicle|201 and Workbench row. Verify list, ID lookup, update and delete on a separate fixture|
|T05 F3/F9|Customer searches for 10–13 December|Available Creta listed with correct daily price|
|T06 F4/F5|Quote and reserve that range|3 days, INR 7,500, one pending hold and history row|
|T07 F4|Another customer requests 12–14 December|409 while pending and after confirmation. 13–14 allowed|
|T08 F6|Simulator succeeds|Payment lookup succeeds, one invoice and eventual CONFIRMED|
|T09 F5/F6|Simulator declines another hold|FAILED, no confirmation or invoice, range bookable again|
|T10 F7|Consume booking and payment events|Receipt and one final booking confirmation visible to owner after success|
|T11 N3|Access guarded route without token then as wrong role|401 then 403, no state change|
|T12 F8|Advance clock, staff picks up then records return|Actor and times saved, RETURNED in history, return notice and feedback option|

## Phase 4 booking checks

Use the [Workbench and PowerShell setup](../README.md#booking-setup). Run `.\mvnw.cmd clean verify` in booking-service, vehicle-service and api-gateway. Set BOOKING_TEST_DB to booking_db_test and VEHICLE_TEST_DB to vehicle_db_test in the corresponding terminals. Check skips as well as build status.

BookingHttpTest uses mocked persistence, a mocked JWT decoder and HTTP peers through simple discovery. It covers profile and vehicle requests, validation, ownership, price, holds, roles, overlap and outages. BookingMySqlTest uses real MySQL transactions, randomized test IDs and simulated service responses. A barrier starts two independent writers on an empty vehicle. Expect one success and one conflict. Same-key duplicates must return one stored booking. Other checks cover interval boundaries, cancellation versus expiry, idempotency, ownership, release and fleet version changes. Records remain in the test schema.

Run the [Postman sequence](API_CONTRACTS.md#phase-4-booking) separately. The larger two-process contention test, fleet crash recovery drills, actual scheduled timing, certificate-backed service calls and MySQL results require local verification. Payment and Kafka tests belong to Phase 5.

## Phase 3.4 gateway checks

Run `.\mvnw.cmd clean verify` from backend/api-gateway. GatewayTest uses a random WebFlux port, Spring's reactive simple discovery client, separate loopback HTTP peers and a mocked JWT decoder. It checks routing, bearer forwarding, query strings, status and error responses, header removal, CORS, permissions, claim validation and unavailable instances. VehicleDiscoveryTest exercises the default servlet security chain using a mocked decoder and business service. ProfileHttpTest covers the real downstream ownership rules.

Complete the [Postman checks](API_CONTRACTS.md#phase-34-gateway) with the existing public certificate, MySQL services and Eureka to verify real AuthService signatures end to end. Run VehicleService with the default profile. Keep any unsecured direct tests separate.

## Phase 3.3 discovery checks

Run `.\mvnw.cmd clean verify` in each application directory. EurekaServerTest starts its own server on a random port and checks the dashboard, registry and absence of self-registration. Business tests disable the Eureka client by default. AuthHttpTest and ProfileHttpTest supply local HTTP stand-ins via Spring's simple discovery client. The production LoadBalancer interceptor still resolves logical service names. Removing and restoring entries exercises the missing-instance and recovery paths.

For a separate automated registration check, use a dedicated registry without application traffic. In backend/eureka-server run `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.port=18761 --eureka.server.use-read-only-response-cache=false"`. In another terminal set `$env:EUREKA_SERVER_URL = 'http://127.0.0.1:18761/eureka/'`. From each corresponding client directory run only its registration method:

```powershell
.\mvnw.cmd test "-Dtest=AuthHttpTest#registrationSettings" "-Dtest.eureka=true"
.\mvnw.cmd test "-Dtest=ProfileHttpTest#registrationSettings" "-Dtest.eureka=true"
.\mvnw.cmd test "-Dtest=VehicleDiscoveryTest#registrationSettings" "-Dtest.eureka=true"
```

Each test starts the corresponding application with mocked persistence or business dependencies on a random port. It waits for its own service name, loopback host and actual port to appear through discovery. Stop the test registry and remove the test URL override before normal startup. Complete the [manual checks](API_CONTRACTS.md#phase-33-discovery-checks) separately with MySQL and all three services running.

## Additional gates

- **Auth and User** — Duplicate normalized email, role injection, invalid signature, wrong issuer/audience, expired token, disabled user, stale role, foreign profile and delayed or replayed registration. Confirm no profile overwrite. Test key rotation and log redaction.
- **Vehicle and Booking** — Equal, reversed and past dates fail. Test enclosing, enclosed, identical, adjacent and different-vehicle windows. Start 20 synchronized distinct requests on an empty vehicle across two instances. Expect one success and 19 conflicts. Race maintenance and rate changes against creation. Crash during freeze, recover by operation token and verify no stale allocation.
- **Booking and Payment** — Test just before, exactly at and after expiry. Race cancellation, payment and expiry. Simulate lost provider response, duplicate POST, changed payload under same key, late success and amount mismatch. Verify one charge maximum, one reversal when due and no terminal resurrection. Reject premature pickup, double return and handover during overdue use. Verify report totals and one feedback entry.
- **Kafka and Notification** — Stop broker after commit, crash relay after acknowledgement, replay offsets, reorder success and expiry, inject invalid schema and recover dead letter. Assert durable outbox, one inbox effect per event, no premature confirmation and no maintenance reset on return.
- **Infrastructure N1–N4** — Test all six prefixes, service loss and re-registration, direct service authorization, CORS preflight, denied private endpoints and cross-schema read denial. Validate problem responses, readiness, correlation IDs and sanitized logs. Measure timeout and lag recovery.
- **UI and delivery N5** — Component tests for filters, role navigation, accessible errors, countdown, retry, expired login and empty lists. Browser automation through gateway plus manual keyboard and mobile-width review. Confirm no direct service URL or persistent token. Rehearse clean startup, reset and repeat.

Record build versions, fixture clock, test IDs, observed status, sanitized correlation/event IDs, database assertions and screenshots. Use bounded polling for asynchronous assertions, fail on timeout and capture lag diagnostics. Block release on missing required evidence, duplicate charges, overlap, lost confirmation or unauthorized access.
