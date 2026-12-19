# Architecture proposal

## Runtime and ownership

Docker Desktop manages the host location of Kafka’s named volume. Compose mounts `vehicle-rental_kafka-data` at `/var/lib/kafka/data` inside the container. Moving the development machine’s Docker disk image from C: to D: preserved this mount and the advertised address `localhost:9092`. The Compose file contains no host drive path.

```mermaid
flowchart LR
 UI[React 5173] --> G[Gateway 8540]
 G -. discovery .-> E[Eureka 8761]
 G --> A[Auth 8081] --> AD[(auth_db)]
 G --> V[Vehicle 8082] --> VD[(vehicle_db)]
 G --> U[User 8083] --> UD[(user_db)]
 G --> B[Booking 8084] --> BD[(booking_db)]
 G --> P[Payment 8085] --> PD[(payment_db)]
 G --> N[Notification 8086] --> ND[(notification_db)]
 A <-->|profile provisioning and access checks| U
 B <--> K[Kafka 9092]
 P <--> K
 K --> V
 K --> N
 B -->|customer profile| U
 V <-->|internal REST| B
 P -->|payable snapshot| B
```

Phase 3.3 runs the standalone eureka-server on 127.0.0.1:8761 with the default dashboard at / and the registry at /eureka/. Self-registration and registry fetching are disabled on the server. There is no database, token handling or business logic in this application.

AuthService, UserService, VehicleService, BookingService, PaymentService, NotificationService and the gateway automatically register using spring.application.name and advertise loopback addresses. EUREKA_SERVER_URL overrides http://localhost:8761/eureka/ in each client. Clients fetch the registry every five seconds. Eureka also caches registrations server-side, so a process change need not be visible immediately.

AuthService calls http://user-service/internal/profiles/{id}. UserService calls http://auth-service/internal/accounts/{id}/access. Spring Cloud LoadBalancer resolves these names through Eureka using an interceptor attached only to each business RestClient. The registry connection uses a direct client. Existing timeouts and the X-Profile-Key header remain in effect. The LoadBalancer cache is disabled because Eureka already caches discoveries. An unavailable peer leaves a registration PENDING or returns 503 for account access checks.

React serves the public landing page and two account forms. Customers can browse the protected marketplace, review a vehicle and create a temporary reservation. Other protected feature pages remain placeholders. [Landing](../vehicle-rental-ui/src/pages/Landing.jsx) uses CustomerLayout and makes no inventory request. [AccountForm](../vehicle-rental-ui/src/pages/AccountForm.jsx) shares the AuthLayout split screen, inputs and error handling between sign-in and customer registration. It delegates login to AuthProvider and registration to the existing scoped client. Signed-in customers return to a validated destination or /vehicles, administrators to /admin and staff to /staff by default. See [session and search rules](SECURITY_DESIGN.md#frontend-session-lifecycle-6344).

 Phase 5.1 supplies Kafka on localhost:9092. Phase 5.2 connects Booking and Payment via Kafka. Phase 5.3 adds independent Notification consumers for booking and payment events. The loopback WebFlux gateway uses explicit load-balanced routes to Auth, User, Vehicle, Booking, Payment and Notification through Eureka. It has no database or automatic discovery routes.

Notification writes one persistent in-app notice per event. Booking and Payment make no synchronous call to Notification. The inbox remains independent of checkout and catches up from Kafka within broker retention. Use the booking as current truth because events on separate topics can arrive in either order. Only BookingConfirmed confirms the reservation. Booking emits VehicleReturned for Vehicle and Notification.

## Pickup and return

Pickup reads the authoritative fleet snapshot before starting the transaction. Booking checks its version against the locked vehicle gate, locks the booking and requires a paid confirmation on the scheduled Asia/Kolkata day. One vehicle can have only one physical rental in progress, including overdue rentals. The gate serializes allocation and fleet coordination. The booking lock and version protect competing transitions, including cancellation. Return uses the local gate and booking without a remote call. RETURNED releases the reservation immediately. Fleet eligibility still applies and no fees are computed.

Auth owns credentials and roles, User owns personal details, Vehicle owns fleet and pricing, Booking owns allocation, rental history and handovers, Payment owns financial truth and invoices, Notification owns inbox delivery. Admin screens compose calls across owners. Internal REST uses discovery, bounded timeouts and authenticated service identities. Fail closed on unavailable allocation or price checks. Retry reads with a bound and jitter, replay writes only with the original key. Never wait on another service inside a database transaction.

## Phase 4 boundaries

Booking forwards the customer bearer token to UserService for a live profile and account check before quote or new reservation. Vehicle reads use the private shared header. Both calls precede the local allocation transaction. Vehicle batches date checks in groups of 500, filtering before pagination. The prototype loads matching candidates into memory. A quote or search can become stale before submission.

A fleet writer persists PENDING before freezing. It conditionally claims the operation and commits the vehicle version and COMMITTED outcome together. Abandoned pending writes are fenced by a conditional ABORTED update after 60 seconds. Booking retries recovery every 30 seconds and reopens only on a matching durable outcome. A lost finish response may return 503 after an edit committed. Reload the vehicle before retrying. Outages leave gates frozen. This protocol coordinates participating writers without distributed transactions. Uncoordinated SQL, old JVMs or local-profile edits can bypass it and cause stale gates or operational conflicts. Keep those writers offline.

## Allocation and settlement

1. Vehicle filters operational candidates and asks Booking for a batch conflict check when dates are supplied. Search is advisory. Booking quotes against a Vehicle snapshot. Return days, daily rate, currency and total. On submit recheck the expected price. Reject a changed rate for renewed consent.
2. To serialize fleet changes with reservations, Booking maintains a durable gate row per vehicle. Vehicle first obtains a unique freeze token from Booking for any rate, status or retirement change. Booking locks the gate, rejects incompatible existing allocations, then persists the freeze. While frozen reject new holds. Vehicle commits the edit and a durable completion record locally. Booking unfreezes only for the matching token. Recover abandoned changes by checking the durable Vehicle operation state, never by blind timeout. Reject stale snapshots by comparing the gate's last applied fleet version inside the hold transaction. New vehicles start at version zero. See DATABASE_DESIGN.md.
3. Under the gate lock, expire stale holds, check strict overlap and insert PENDING_PAYMENT. Phase 5 adds BookingCreated in the same transaction via the outbox. Store server time plus 15 minutes as expiresAt. A scheduled sweep and lazy checks use the same guarded transition. Customer commitment here is a reservation request.
4. Payment verifies ownership and obtains amount and deadline from Booking. Persist an attempt before simulated processing. Record terminal outcome and outbox together. On success issue a receipt invoice. React polls booking status with backoff while events propagate. A successful charge alone does not authorize pickup.
5. Booking locks gate then booking and applies the following transitions using database UTC time. Store processed event ID in the same transaction. A concurrent cancel, expiry or success must observe the winning transition.

| From | Trigger and guard | To and side effect |
|---|---|---|
|PENDING_PAYMENT|Matching success before deadline|CONFIRMED, bind payment and emit BookingConfirmed|
|PENDING_PAYMENT|Definitive failure or customer/admin cancel|CANCELLED, release and emit BookingCancelled|
|PENDING_PAYMENT|Now at or after deadline|EXPIRED, release and emit BookingExpired|
|CONFIRMED|Approved cancellation before pickup|CANCELLED, release and request reversal|
|CONFIRMED|Staff/admin handover on pickup date|PICKED_UP, record staff and actual time|
|PICKED_UP|Staff/admin return|RETURNED, record details, release and emit VehicleReturned|

A late success first expires a due hold. For a released booking or a second distinct charge request reversal by payment ID. Ignore duplicate success for the already bound charge. Quarantine mismatched identity, currency or amount and reconcile any charge. Terminal rentals never reopen. Reuse one reversal key across all compensation paths. Payment reconciles unknown outcomes against the simulator before retrying, and periodically compares unsettled successes with Booking. Surface unresolved cases to an admin. A paid cancellation can show refund pending independently of allocation. Never release a picked-up vehicle on a timer. Block handover while another rental remains out, flag overdue conflicts to staff.

### Payment state machine

Booking owns the deadline and final confirmation. Payment reads the booking snapshot through Eureka before opening its local write transaction. Booking and Payment map UTC MySQL DATETIME values directly to Java LocalDateTime and convert to UTC instants at the API boundary. Asia/Kolkata applies to rental calendar dates. The owner tested this correction locally.

Kafka can be offline when Payment commits. The outbox preserves the result until publication succeeds. Booking checks the deadline under lock when processing success, even if capture occurred earlier. A released hold stays closed and requires compensation. See the [outage exercise](KAFKA_EVENTS.md#phase-52-runtime).

Phase 5.2 implements deterministic in-process simulation. Payment flushes PROCESSING to obtain the unique ID, settles and writes the receipt and event within the **same transaction**. Reversal also completes in one local transaction. No external provider can time out between capture and commit. Resolve an unknown HTTP response by replaying the same key. The UNKNOWN, PENDING reversal and REVIEW states below describe a future external provider. The local reconciler checks up to 20 older successful payments each minute, prioritizing least recently checked records. It compares the booking outside the payment lock and reverses released or superseded charges. Confirmation still requires the success event. Missing, inconsistent or dead-lettered outcomes require operator investigation.

#### Target provider semantics

Payment creates PROCESSING with bookingId as the unique business key. Use paymentId as the stable simulator operation key. A definitive decline marks FAILED and emits PaymentFailed. A timeout marks UNKNOWN and triggers status lookup with the same key. Only a verified capture moves PROCESSING or UNKNOWN to SUCCESSFUL and creates an invoice and PaymentSuccessful atomically. If unresolved at the deadline, Booking expires independently. A later verified decline ends the attempt, while a later capture requires compensation.

Keep the original payment outcome immutable after settlement. RefundRequested creates a separate reversal in PENDING. A verified refund marks it REFUNDED and emits PaymentRefunded. Retry ambiguous results by checking the same refund reference. Escalate exhausted retries to REVIEW and keep the booking closed. A reconciliation worker compares paid records with released bookings and schedules missing reversals under the same unique payment key.

## React application

BrowserRouter mounts in main.jsx. [App.jsx](../vehicle-rental-ui/src/App.jsx) nests routes under a shared guard and composes the [layouts](../vehicle-rental-ui/src/layouts) through Outlet. The [catalog](../vehicle-rental-ui/src/routes/catalog.js) defines page titles, positive decimal ID parameters, parent navigation and safe destinations. Location changes reset transient menus and focus main. DevelopmentPreview owns isolated demonstration state at /dev/showcase (Vite DEV only).

The five presentations are public and signed-in customer, authentication, administrator and staff. The last two share WorkspaceLayout. When the desktop navigation replaces a drawer, release the modal and focus main if its trigger disappeared. The 28 destinations comprise three public, ten customer, eight administrator, six staff and one shared route. Forbidden and missing-page states are separate. Production hosting needs SPA fallback to index.html for direct page loads while preserving asset and API routes.

| Audience | Routes | Default after login |
|---|---|---|
| Public | /, /login, /register | Signed-in login and registration visits return to a permitted destination |
| CUSTOMER | /vehicles, /vehicles/:vehicleId, /booking/:vehicleId, /payment/:bookingId, /booking-confirmation/:bookingId, /my-bookings, /my-bookings/:bookingId, /my-bookings/:bookingId/invoice, /my-bookings/:bookingId/feedback, /profile | /vehicles |
| ADMIN | /admin, /admin/vehicles, /admin/vehicles/new, /admin/vehicles/:vehicleId/edit, /admin/bookings, /admin/bookings/:bookingId, /admin/users (known-ID lookup), /admin/reports | /admin |
| STAFF | /staff, /staff/pickups, /staff/rentals, /staff/pickups/:bookingId, /staff/rentals/:bookingId/return, /staff/vehicles | /staff |
| All three signed-in roles | /notifications in the current role's shell | Own inbox only |
| System | /forbidden, wildcard missing page and render error fallback | Recovery links |

### Booking Review (6.3.5.3)

The CUSTOMER route `/booking/:vehicleId` requires a positive signed-long string and exactly one pickupDate and returnDate, with pickup today or later in Asia/Kolkata and a later return. Route changes discard stale reads. After checking vehicle identity and operational availability, the authenticated Gateway client sends POST /api/bookings/quote with vehicleId, pickupDate and returnDate. The 200 response must match all three plus half-open days, INR currency and valid dailyRate × days = totalAmount in paise. No hold exists yet.

Explicit confirmation locks edits and repeat clicks synchronously. POST /api/bookings adds expectedDailyRate from the quote and currency to the same fields, with a UUID Idempotency-Key. BookingService derives ownership from the JWT, serializes allocation and commits the booking, replay result and outbox together. PRICE_CHANGED requires a fresh quote and confirmation with a new key. OVERLAP requires different dates. Neither triggers automatic submission.

For timeouts, interruption, BUSY or ambiguous failures keep the exact body and key across client navigation. Only a user retry can resend. Aborting cannot prove rollback. Reload, sign-out, expiry or closing the tab loses in-memory recovery. Verify customer bookings before starting over. Persistent authentication remains a Phase 7 proposal requiring approval.

The server retains the original 201 snapshot per actor, operation and key in request_keys, with no cleanup observed. Changed input conflicts. Once the ID is known retry only GET /api/bookings/{bookingId}. Check owner, terms, PENDING_PAYMENT, absent payment and both server expiresAt deadlines before replacing the route with /payment/{bookingId}. The local clock is advisory. The server enforces expiry. No countdown or payment request runs here.

### Vehicle reads (6.3.5.2)

[Vehicles](../vehicle-rental-ui/src/pages/Vehicles.jsx) uses the [vehicle module](../vehicle-rental-ui/src/api/vehicles.js) through the scoped Gateway client. GET /api/vehicles uses AVAILABLE, zero-based page (0–21474835), size (1–100, UI default 6), optional case-insensitive q substring on name or registration (100 characters), exact case-insensitive vehicleType (50), inclusive positive maxPrice (8 integer and 2 fractional digits) and optional paired pickupDate and returnDate. The URL stores applied filters. Submitting resets page. History navigation remounts the route and cancels obsolete reads. Only marketplace filter keys survive authentication. For GET /api/vehicles/{id} the return path now also accepts a validated date pair, extending the earlier pathname-only detail rule. IDs stay decimal strings.

VehicleService returns items, page, size and total. It filters conflicts through BookingService before slicing dated results. Undated AVAILABLE is operational only. Details require explicit available=true for the current valid dates and AVAILABLE status. Editing dates invalidates the previous check. The estimate multiplies the decimal INR rate in integer paise by the half-open UTC calendar-day difference. Only validated dates pass to /booking/:vehicleId. Availability is advisory and BookingService supplies the authoritative quote.

The provider-scoped [Axios client](../vehicle-rental-ui/src/api/client.js) uses JSON, a 15-second timeout and caller/session abort signals. Pass relative paths such as /vehicles and Axios params separately. Successful responses preserve headers. Normalized failures retain status, code, message, fieldErrors, correlationId and retryAfter where supplied. Distinguish cancellation, timeout, network, blocked request and HTTP errors. Use safe 5xx messages. Handle conflicts and preconditions in features. No automatic retries or global mutation keys. The [auth module](../vehicle-rental-ui/src/api/authApi.js) accepts a caller-owned UUID for registration replay and returns CREATED or PENDING without signing in.

Repository-root `vehicle-rental-ui/` (PDF pp. 27–31) uses Vite, React with JavaScript and JSX, React Router and Axios. Keep shared UI in `components/` and API calls in `api/`. Use React Context for authentication and theme. See the [screen, route and API mapping](MOTOR_DESIGN.md).

Use Tailwind CSS with semantic MOTOR CSS custom properties and a single component tree for both themes. Use Lucide React where it matches the Stitch icon treatment. Adapt customer, checkout and operational layouts responsively.

Serve development on `http://localhost:5173`. Configure `VITE_API_BASE_URL=http://localhost:8540/api` for the shared Axios client. Send Bearer tokens only to protected Gateway routes. Never call internal services, Eureka or Kafka from the browser. Keep JWTs in memory and require login after reload or expiry. Clear the session on logout or protected 401. Show access denied on 403. Route guards supplement server authorization.

Show loading, empty, validation, conflict and retry states. Preserve submitted keys across ambiguous responses. Refresh on conflict, stop polling on terminal state or unmount and clear personal caches at logout. Display dates without converting calendar days through browser UTC offsets.

## Build selection

| Component | Proposed baseline |
|---|---|
|Backend|JDK 21, Maven 3.9.11 via per-app Wrapper, com.wtn, JAR. All six applications use Spring Boot parent 4.1.2 with spring-cloud-dependencies 2025.1.5 per the [Cloud release announcement](https://spring.io/blog/2026/11/20/spring-cloud-2025-1-5-has-been-released/) and [Java/Maven requirements](https://docs.spring.io/spring-boot/4.1/system-requirements.html). Spring Cloud compatibility verification stays enabled.|
|Managed libraries|Use Boot dependency management for MVC, validation, Actuator, JPA, MySQL Connector/J, Flyway with MySQL module, Security resource server and JOSE, Spring Kafka, JUnit and Mockito. Cloud BOM owns Eureka server/client, LoadBalancer and Gateway Server WebFlux. Keep MVC and JPA out of gateway. Maintain [REST contracts](API_CONTRACTS.md) and use Postman for manual testing.|
|Data|Use the existing MySQL 8.0.40 InnoDB server at localhost:3306 with private schemas for each business service and its integration tests. The local broker uses the official [Apache Kafka 4.4.0 JVM image](https://kafka.apache.org/44/getting-started/quickstart/) in combined KRaft mode. The Boot 4.1.2 BOM manages kafka-clients 4.2.2 and spring-kafka 4.1.2. [Protocol negotiation](https://kafka.apache.org/44/design/protocol/) allows these older clients to use the newer broker's common API versions. No Java service currently includes a Kafka dependency.|
|UI|Node 24 LTS with bundled npm, [Vite 8](https://vite.dev/blog/announcing-vite8), React and React DOM 19.2.x, react-router-dom 7.x and Axios 1.x. Commit exact tested npm lockfile.|

These are planning baselines. Check supported patches and advisories before generation, verify dependency trees and service startup before adoption. Use Spring Initializr with wrappers, IntelliJ or Eclipse for Java, VS Code for React, Workbench and Postman for inspection. Under com.wtn.vehicle and equivalent roots separate controller, service, repository, entity, dto and exception with GlobalExceptionHandler. Keep application.properties environment-driven. Lombok optional.
