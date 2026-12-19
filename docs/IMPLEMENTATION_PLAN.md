# Incremental delivery plan

## Phase 6.3.3 closure and next approval

**Approved and closed, 18 December 2026.** The [MOTOR inventory and compatibility review](MOTOR_DESIGN.md) records the native Stitch evidence, adaptations and limitations. Backend compatibility was assessed by static source review only. No new live API checks or backend tests were run. The 114 passes below belong to Phase 6.2. See the [approved decisions](DECISIONS.md#phase-633-frontend-scope).

### Phase 6.3.4 foundation

**6.3.4 approved and closed.** See [foundation evidence](TESTING_STRATEGY.md#phase-6345-foundation-verification).

6.3.4.1 initialization used the Vite React JavaScript template. Node 24.14.0 and npm 11.5.2 passed installation, clean `npm ci`, lint, one Vitest/jsdom render test, production build and dependency audit (zero reported vulnerabilities). The strict localhost server returned HTTP 200 on 5173. Headless Chrome rendered all three lines with Tailwind layout and typography and no console errors. The server exited normally. No API or backend integration was tested.

Direct versions from [package-lock.json](../vehicle-rental-ui/package-lock.json) at initialization:

- Runtime — react and react-dom 19.2.9, react-router-dom 7.18.8, axios 1.22.0, lucide-react 1.94.0, tailwindcss 4.3.5.
- Build and lint — vite 8.4.4, @vitejs/plugin-react 6.3.1, @tailwindcss/vite 4.3.5, eslint 10.17.0, @eslint/js 10.0.1, globals 17.15.0, eslint-plugin-react-hooks 7.1.1, eslint-plugin-react-refresh 0.5.8.
- Tests — vitest 5.1.2, jsdom 29.1.1, @testing-library/react 16.3.3, @testing-library/jest-dom 8.0.0, @testing-library/user-event 14.6.15.

| Checkpoint | Scope | Verification for approval |
|---|---|---|
| 6.3.4.1 | React project initialization | Confirm compatible dependencies, lockfile, development startup on 5173 and production build. |
| 6.3.4.2 | Design tokens, themes and reusable UI components | Exercise the nine primitives, keyboard states and theme switching against MOTOR. |
| 6.3.4.3 | Customer, authentication, administrator and staff layouts | Check header variants, workspace navigation and drawers at 390, 768, 1280 and 1440 px. Checkout remains future customer work. |
| 6.3.4.4 | Routing, authentication infrastructure and API client | Test role guards, expiry, logout, Gateway-only requests and error handling with mocked responses. |
| 6.3.4.5 | Foundation testing and visual verification | Record clean install, passing tests, build and both-theme comparisons including focus and responsive behavior. |

Run `npm ci`, `npm test` and `npm run build` when the respective scripts and lockfile exist. Customer integration (6.3.5), operational workspaces (6.4) and final integration (7) follow separate approvals. Before submission, resolve the [F2 review](REQUIREMENTS.md#submission-review) and verify the PDF p. 34 demonstration cases and pp. 35–36 deliverables.

### Phase 6.3.5 customer frontend

**6.3.5.1 completed and closed on 19 December 2026.** All 123 frontend tests passed. The owner verified the public screens, MySQL records, administrator and staff redirects, real session expiration and Postman replay and login cases. See [acceptance evidence and limitations](TESTING_STRATEGY.md#phase-6351-public-screens).

**6.3.5.2 completed and closed.** The owner reported successful live acceptance for C02 and C03. All 150 automated frontend tests passed. See [evidence and fixture limits](TESTING_STRATEGY.md#phase-6352-vehicle-marketplace).

**6.3.5.3 completed and closed with documented verification limitations.** The owner accepted C06 quotes, explicit creation and duplicate prevention and waived further independent database, expiry and Kafka checks. See [verification evidence](TESTING_STRATEGY.md#phase-6353-booking-review). Phase 6.3.5.4 Payment and Booking Confirmation remains unstarted pending separate approval.

**Phase 7 proposal requiring explicit approval.** Evaluate secure persistent authentication across document reloads and new tabs as a production-readiness improvement. The current design retains JWTs in memory only.

Use the [screen IDs and operation keys](MOTOR_DESIGN.md#operation-index) with [Gateway contracts](API_CONTRACTS.md). For future live checks assume Eureka, Gateway 8540, the participating services' MySQL schemas and Auth for a valid customer session. The table lists functional dependencies beyond that base. Include Kafka for event delivery and any required consumer startup. Keep manual REST checks in Postman.

| Implementation order | Screens and operations | Live dependencies and decision points |
|---|---|---|
| 1 Public landing, login and registration | C01, C04–05 · L R | Static landing needs none. Auth for login, User for profile provisioning. Handle CREATED/PENDING. Validated vehicle search and rental dates survive sign-in and registration. Fragments are dropped. |
| 2 Marketplace and details | C02–03 · V D | Vehicle, plus Booking for availability by date. Verify image rights and mapping before using local assets. |
| 3 Quote and create | C06 · Q B | Booking and Vehicle. Use server pricing, reconcile conflicts and reuse the creation key only for identical retries. |
| 4 Simulated payment and confirmation | C07–08 · Pay P I | Payment, Booking, Kafka. Wait for Booking confirmation, reconcile uncertain results and rebook after definitive failure. |
| 5 History, details and cancellation | C09–10 · H I Cancel D P | Booking for history and cancellation, Vehicle for details, Payment and Kafka for refund reconciliation. |
| 6 Invoice and private feedback | C11–12 · Invoice I Feedback | Payment for receipts and Booking for rental state and feedback. Add Vehicle or User only for supported enrichment. |
| 7 Profile and polling | C14, C13 · U Edit N Read | User for versioned edits, Notification for inbox and reads, Kafka and producers for new events. |
| 8 Integrated customer journey | C01–14 · all above | All six services and Kafka. Verify live CORS, ownership, expiration, asynchronous outcomes and responsive visuals. Introduce Playwright at approved browser integration. |

Administrator and staff features, deployment and production visual comparison remain deferred. Known-ID lookup does not satisfy a complete account directory. Review mandatory F2 against Project.pdf pp. 2, 18 and 21 before submission.

## Phase 6.2 private feedback and admin summary

**Completed December 18, 2026.** Approved Q8 covers one private rating per returned rental and an admin summary by pickup range. The [closure review](TESTING_STRATEGY.md#phase-62-checks) confirmed 114/114 tests passed across five modules with no failures, errors or skips. The owner verified booking 6, privacy, replay, report authorization and date boundaries through Postman and MySQL Workbench.

## Phase 6.1 pickup and return

**Completed December 18, 2026.** The owner reported successful pickup and return for booking 6, authorization checks, idempotent retries, cancellation restrictions, MySQL persistence, notification delivery and Kafka outage recovery. The [Postman walkthrough](API_CONTRACTS.md#phase-61-pickup-and-return) covers STAFF and ADMIN handovers, retries, conflicts, customer redaction and availability. Use [startup and SQL checks](../README.md#handover-setup) and the [verification breakdown](TESTING_STRATEGY.md#phase-61-handover-checks).

Review of the Phase 6.1 Surefire XML reports confirmed 104/104 passed, including the 91-test Phase 5 baseline and 13 additional tests. Zero failures, errors or skips. This supersedes the earlier run with 38 database-dependent skips.

## Previous baseline

**Phase 5.3 notification implementation and local verification complete.** All 91 regression tests passed. The gateway stays on 8540 and Jenkins on 8080.

| Phase | Work | Exit evidence |
|---|---|---|
|1 Analysis and architecture|Review source, requirements, boundaries, schemas, contracts, threats, risks and tests.|Twelve Markdown files and page traceability approved.|
|2 Vehicle foundation · Complete|Independent Maven Wrapper, Java 21 JAR, MySQL migrations, Actuator, Postman collection, versioned CRUD and local-only access.|All six Postman operations and all nine automated tests passed with MySQL on localhost:3306.|
|3.1 AuthService · Complete|Registration, login, BCrypt, JWT issuance and validation, customer-only signup, private auth_db schema.|All 12 automated tests passed. The project owner verified both endpoints and negative scenarios using Postman and MySQL.|
|3.2 UserService and Auth integration · Complete|Synchronous REST provisioning, pending retries, persistent RSA signing, ownership and live role checks.|The project owner verified the integrated services and reported all 25 tests passing.|
|3.3 Eureka and service discovery · Complete|Local eureka-server, client registration and name-based Auth/User REST calls.|All 40 tests passed. The project owner verified discovery and profile recovery locally.|
|3.4 API Gateway · Complete|WebFlux gateway, explicit discovery routes, CORS and JWT role checks at gateway and VehicleService.|The owner reported 53/53 tests passing and all locally performed Postman checks passing. See the evidence below.|
|4 Booking and search · Complete|BookingService 8084, availability, fleet gates, quotes, holds, history, cancellation and expiry.|All 44 tests passed. The owner verified the booking lifecycle through the gateway and checked MySQL records.|
|5.1 Local Kafka · Complete|One combined JVM broker and KRaft controller, persistent storage and explicit topics.|Windows client discovery, smoke round trip, restart and container recreation passed.|
|5.2 · Complete|Payment simulator, gateway, invoice, booking settlement, Kafka, refunds and reconciliation.|70/70 automated tests passed. The owner verified checkout, refund and recovery after a Kafka outage.|
|5.3 · Complete|Persistent notification inbox, owner-only API and two Kafka consumers.|91/91 regression tests passed, including 20 notification tests. The owner verified live delivery and recovery.|
|6.1 Pickup and return|Implement Q7, staff handovers and return delivery.|Complete. All 104 tests passed and the owner verified the local handover and recovery checklist.|
|6.2 Feedback and reports|One private rating per returned rental and admin status counts by pickup range.|Complete. Concurrent uniqueness, owner-only visibility, report boundaries and authorization verified.|
|Later React work|Create UI with Vite, Router, Axios, auth context and role screens.|Browser completes customer, admin and staff journeys through gateway. Returned rental appears in history with feedback. Invoice and notices visible. UI tests and production build pass.|
|7 System verification and submission|Resolve Q9 for demo. Run full test matrix, fresh installation, failure drills and demonstration. Package evidence.|All twelve PDF cases pass with linked artifacts. Eight wrappers verify independently. No secrets in deliverables. Reproduce demo from clean checkout and review all fifteen submission items.|

## Phase 5.3 implementation · 2026-12-18

[Setup and SQL](../README.md#notification-setup) · [Postman](API_CONTRACTS.md#phase-53-notifications) · [Kafka groups](KAFKA_EVENTS.md#phase-53-notification-consumers) · [Recovery checks](TESTING_STRATEGY.md#phase-53-notification-checks)

**Reported manual verification.** The owner verified consumption of retained Kafka events, notification generation, customer-specific retrieval, pagination, unread filtering, idempotent mark-as-read, ownership protection, MySQL persistence, duplicate prevention, downtime and catch-up, Eureka registration and gateway routing.

**Automated evidence.** The 14 Surefire XML reports confirm all 91 expected cases passed across separate runs. VehicleService reports date from December 17 and the others from December 18.

|Application|XML reports|Tests|Passed|Failures|Errors|Skipped|
|---|---:|---:|---:|---:|---:|---:|
|NotificationService|4|20|20|0|0|0|
|PaymentService|3|18|18|0|0|0|
|BookingService|2|26|26|0|0|0|
|VehicleService|4|13|13|0|0|0|
|API Gateway|1|14|14|0|0|0|
|Total|14|91|91|0|0|0|

NotificationService passed 4 HTTP, 10 event, 1 real Kafka and 5 MySQL tests. The December 18 BookingService rerun passed all 13 HTTP and 13 MySQL cases, resolving the earlier skips. See [recovery coverage and limitations](TESTING_STRATEGY.md#phase-53-notification-checks).

## Phase 5.2 implementation · 2026-12-17

[Setup](../README.md#payment-setup) · [Postman](API_CONTRACTS.md#phase-52-payments) · [Delivery](KAFKA_EVENTS.md#phase-52-runtime)

The owner verified customer authentication, booking creation, simulated success, automatic Kafka confirmation, payment lookup on 8085 and 8540, invoice generation and retrieval, idempotent replay, duplicate prevention, confirmed cancellation and automatic refund. The UTC mapping fix was tested locally.

With Kafka offline, payment 2 for booking 4 committed for INR 7,500.00. The unpublished outbox row persisted. After Kafka restarted, publication and booking confirmation completed automatically. This exercise covered delivery while the hold remained eligible.

Latest available Surefire XML per application on 2026-12-17, with local report times. These runs were separate. All expected cases are accounted for.

|Application|Time|XML reports|Tests|Passed|Failed|Errors|Skipped|
|---|---|---:|---:|---:|---:|---:|---:|
|PaymentService|16:32|3|18|18|0|0|0|
|BookingService|16:53|2|26|26|0|0|0|
|VehicleService|16:54|4|13|13|0|0|0|
|API Gateway|16:27|1|13|13|0|0|0|
|Total| |10|70|70|0|0|0|

Payment passed 9 HTTP, 7 MySQL and 2 relay tests. Booking passed 13 HTTP and 13 MySQL tests. Vehicle passed 3 discovery, 3 unit, 6 integration and 1 default-security test. Gateway passed 13 tests. The XML counts match the owner's final results.

The production fix maps UTC DATETIME values directly in Booking and Payment. The MySQL tests compare the stored expiry to the booking response and the invoice issue time to the payment timestamp. Both payment and invoice GET routes use bookingId. See [coverage and remaining live scenarios](TESTING_STRATEGY.md#phase-52-payment-checks).

## Phase 5.1 verification · 2026-12-17

**Post-migration verification passed.** The project owner moved Docker Desktop’s disk image from C: to D: in Docker Desktop settings. Docker and Kafka resumed operation without project configuration changes. Read-only checks confirmed the original named volume, localhost-only port binding, advertised broker address and unchanged topic IDs, partition counts and replication factors. The consumer retrieved the original smoke message at partition 0, offset 0. No volume recreation or topic writes were needed for these checks.

Windows 11 Pro had Docker Desktop installed but stopped, Docker Engine 29.8.2 and Compose v5.5.1. Port 9092 was free. No existing local Kafka broker, Kafka container or repository Compose setup was found. The existing Docker Desktop Linux engine started successfully.

- The [local broker](../README.md#local-kafka) runs apache/kafka:4.4.0. Kafka CLI metadata showed one unfenced broker at localhost:9092, node 1 and a single controller voter. Windows Test-NetConnection succeeded. The official Kafka 4.2.2 CLI ran directly on Windows, negotiated API versions, listed all four topics and read the smoke message. The temporary distribution was checked against Apache's SHA-512 and removed.
- All nine business partitions had broker 1 as leader and in-sync replica. Every business end offset remained zero. Topic creation was repeated without replacing topics. Automatic creation is disabled. Offsets, transaction state and share coordinator state use one replica. Transaction and share coordinator minimum ISR are one.
- The producer wrote `vrms-smoke-20261217-51` to dev-smoke-test partition 0 at offset 0. The consumer read the same value before and after restart and after Compose recreated the container. The named volume vehicle-rental_kafka-data remained mounted read-write at /var/lib/kafka/data. Temporary connection warnings cleared during startup.
- The broker JVM heap is configured for 256–512 MiB. Docker stats sampled roughly 322 MiB after startup, with higher CPU during CLI work. This single-node test demonstrates persistence across graceful restarts. It does not test failover, application integration, outbox recovery or consumer deduplication.

No service dependency, application logic, MySQL schema or existing topic data changed. At that milestone application events, payments and notifications were deferred. See [event contracts](KAFKA_EVENTS.md).

## Phase 4 verification

The available Maven Surefire reports match the owner's final results for all three applications. All 44 tests passed with zero failures, errors or skips. The earlier run skipped 16 database tests because credentials and test schema variables were unavailable. All 16 now have passing reports.

| Application | Passed | Skipped |
|---|---:|---:|
| BookingService | 19 | 0 |
| VehicleService | 13 | 0 |
| API Gateway | 12 | 0 |
| Total | 44 | 0 |

The owner verified BookingService registration with Eureka, routing through port 8540, customer authentication, rejection of admin booking requests and unavailable vehicles, quotation and pricing, PENDING_PAYMENT creation, persistent idempotency, overlap rejection, adjacent rentals, retrieval, customer history, cancellation, automatic expiry and MySQL records.

The MySQL tests confirmed one winner for conflicting requests on an empty vehicle, one booking for concurrent duplicate keys and safe cancellation versus expiry. The fleet gate test rejected allocation during a freeze, stale vehicle versions and maintenance that would displace a hold. It used simulated VehicleService responses.

**Unverified scenarios** include contention across separate BookingService JVMs, live maintenance or rate edits racing reservation creation, a crash during a freeze, a lost finish response and recovery after a service restart. These remain [follow-up checks](TESTING_STRATEGY.md#phase-4-booking-checks). The [security limitations](SECURITY_DESIGN.md#phase-4-booking-security) and [fleet coordination limits](ARCHITECTURE.md#phase-4-boundaries) still apply.

Phase 4 deferred payment and Kafka. Phase 5.2 added payment identity, authenticated booking lookup, settlement, refunds, outbox and inbox records and Kafka delivery. Phase 5.3 adds the notification inbox.

## Phase 3.4 verification

All five Maven Wrapper clean builds succeeded. The packaged gateway started on loopback port 8540 with the existing certificate and received HTTP 204 from Eureka during registration. The temporary gateway was stopped afterward.

The owner reported 53/53 passing. The available Maven Surefire reports show zero failures and zero errors across all five applications.

| Application | Owner reported passed | Report passed | Report skipped |
|---|---:|---:|---:|
| Eureka Server | 1 | 1 | 0 |
| AuthService | 18 | 15 | 3 |
| UserService | 11 | 10 | 1 |
| VehicleService | 12 | 12 | 0 |
| API Gateway | 11 | 11 | 0 |
| Total | 53 | 49 | 4 |

The available reports skipped three AuthMySqlTest cases and one ProfileMySqlTest case. Their final passes rely on the owner's run. The owner confirmed all locally performed Postman checks passed. Restarting the outdated Phase 3.3 VehicleService JVM resolved CUSTOMER 403 responses on both 8082 and 8540 without any production code change.

**Verification limits.** The owner did not provide a case-by-case Postman log. Live staff and admin mutations, cross-customer denial, expired tokens, internal route denial, CORS and outage recovery through the gateway remain individually unconfirmed. The [isolated gateway tests](TESTING_STRATEGY.md#phase-34-gateway-checks) use simulated peers and mocked JWT decoding. See the [Postman checks](API_CONTRACTS.md#phase-34-gateway).

**Security limits.** VehicleService trusts signed roles until token expiry. Immediate fleet revocation and audit records remain outstanding. Keep the unsecured local profile isolated and use the secured default for gateway traffic. See [security design](SECURITY_DESIGN.md#phase-34-gateway-and-fleet-security).

## Phase 3.3 verification

The local Maven Surefire reports match the project owner's results. Eureka Server passed 1/1, AuthService 18/18, UserService 11/11 and VehicleService 10/10. All 40 tests passed with zero failures, errors or skips, including the 11 database-backed tests skipped in the earlier run. The separate registration checks below reran existing tests and are excluded from these totals.

Standalone Eureka uses Java 21, Spring Boot 4.1.2 and Spring Cloud 2025.1.5. The dashboard and registry test passed. A separate automated check registered AUTH-SERVICE, VEHICLE-SERVICE and USER-SERVICE individually against an isolated Eureka server on port 18761. Each test client discovered its own random port. During that check UserService initially tried to load-balance the registry address. Limiting the interceptor to business calls corrected the failure and the registration check passed on retry.

The project owner started all four applications locally and confirmed all three microservices registered with Eureka. The [manual checks](API_CONTRACTS.md#phase-33-discovery-checks) covered the registry APIs in Postman, service discovery, inter-service calls, customer registration, login, profile retrieval, pending profile recovery and MySQL records. See the [automated checks](TESTING_STRATEGY.md#phase-33-discovery-checks) for repeatable discovery tests.

## Phase 3.2 verification

The project owner reported the following final automated results for the existing MySQL server on localhost:3306.

| Service | Passed | Failed | Errors | Skipped |
|---|---:|---:|---:|---:|
|AuthService|16|0|0|0|
|UserService|9|0|0|0|

Both services started successfully. The project owner verified registration, login, automatic profile creation, JWT-protected profile retrieval and updates, unauthorized access rejection and recovery of pending profiles. MySQL records, persistent RSA signing keys and shared service authentication were also verified.

The local Surefire reports available at review confirmed all 16 AuthService tests and eight UserService tests. They showed ProfileMySqlTest as skipped, so the ninth UserService pass is based on the owner's final run. To reproduce the checks, follow the [two-terminal setup](../README.md#two-powershell-terminals) and [Postman examples](API_CONTRACTS.md#userservice-in-phase-32).

## Phase 3.1 verification

The project owner reported a final run of 12 tests with 0 failures, 0 errors and 0 skipped. The suite contains seven AuthServiceTest cases, three AuthHttpTest cases and two AuthMySqlTest cases. The final run included both MySQL tests skipped in the earlier build.

The project owner verified [registration and login](API_CONTRACTS.md#authservice-in-phase-31), JWT generation, BCrypt password hashing and negative scenarios using Postman and the existing MySQL server on localhost:3306. See the [Workbench and Maven instructions](../README.md#run-authservice-locally) to repeat the checks.

## Phase 2 verification on localhost:3306

On 2026-12-15 VehicleService connected to MySQL 8.0.40 at localhost:3306/vehicle_db. Flyway applied V1, Hibernate initialized successfully and Workbench showed all five expected tables. Live checks on 8082 returned UP for health and the expected 403 for GET /api/vehicles under the default profile.

The project owner verified all six operations in Postman against the existing server. Creation, listing, retrieval by ID, price update, transition to MAINTENANCE and retirement succeeded. MySQL confirmed that the vehicle remained in vehicle_db.vehicles with status RETIRED and version 3.

The final Maven Surefire reports confirm that all nine tests passed with zero failures, zero errors and zero skipped. VehicleTest passed two unit tests, VehicleIntegrationTest passed six integration tests and DefaultSecurityTest passed one security test. The database-backed tests use vehicle_db_test. See the [VehicleService setup](../README.md#database-setup) to repeat the checks.

## Historical Phase 2 verification on port 3308 · 2026-12-15

From backend/vehicle-service run db/setup.sql as administrator, grant the classroom account schema access and set DB_USERNAME and DB_PASSWORD. DB_HOST and DB_PORT default to 127.0.0.1 and 3306. Set VEHICLE_TEST_DB=vehicle_db_test for the MySQL suites. Follow [setup and commands](../README.md#database-setup).

- Ran `.\mvnw.cmd clean verify` with Java 21.0.5, Maven 3.9.11 and Boot 4.1.2. Nine tests passed, zero failures, errors or skips. Two unit tests, six local MySQL integration tests and one default security test. Concurrent registration returned one 201 and one 409. Default profile denied GET, POST, PUT and DELETE.
- Started `java -jar target/vehicle-service-0.0.1-SNAPSHOT.jar --spring.profiles.active=local` on 127.0.0.1:8082. An isolated MySQL 8.0.40 process on 3308 hosted vehicle_db and vehicle_db_test. Flyway V1 and Hibernate validation succeeded. MySQL 8.4 remains untested.
- Health reported UP. Replayed the eight [collection](../backend/vehicle-service/postman/VehicleService.postman_collection.json) requests via an HTTP harness, without running the Postman GUI. Create 201, duplicate 409, search/read/update/status 200, retirement 204 and retired detail 200. MySQL CLI confirmed version 3 and retirement timestamp.
- No service credentials were supplied for the existing MySQL instance. The temporary instance is separate. The Unix wrapper reported Maven 3.9.11 under Git Bash on Windows. Native Linux was not tested.
- Phase 3.4 adds JWT checks, actor-specific request keys and role restrictions. Audit records remain planned. Phase 4 adds date conflicts, fleet freezes and change recovery. Phase 6.1 adds last-return processing.

## Local demonstration topology

Start MySQL with six private schemas, Kafka broker and Eureka. Start Auth and other business processes with readiness checks, then Gateway and the React dev server or static build. Verify registrations and consumer readiness before seeding. Use separate Java processes or isolated containers. Docker Compose is optional. Stop ingress before draining workers. Preserve database and broker volumes for recovery tests. No public hosting or repository push is implied.

## Final submission inventory (pp. 35–36)

| # | Required deliverable | Planned evidence |
|---|---|---|
|1|Project abstract|README overview refined with delivered scope|
|2|SRS|Approved REQUIREMENTS and decisions|
|3|Architecture diagram|ARCHITECTURE runtime view|
|4|Use case diagram|Actor view below|
|5|ER diagram|DATABASE_DESIGN plus final migrated model|
|6|Database scripts|Six migration histories and demo seed|
|7|Spring Boot sources|Six business and two infrastructure roots with wrappers|
|8|Frontend sources|vehicle-rental-ui with lockfile|
|9|REST documentation|[API_CONTRACTS.md](API_CONTRACTS.md)|
|10|Postman collection|Gateway scenarios and sanitized environment|
|11|JUnit and Mockito tests|Suites and reports for all apps|
|12|Screenshots|Role journeys, failures and discovery|
|13|GitHub link|README repository URL|
|14|Final report|Design, implementation, tests, limitations and results|
|15|Demo and presentation|Rehearsed Creta scenario and slides|

### Use cases

```mermaid
flowchart LR
 C[Customer] --> I([Register, sign in and manage profile])
 C --> R([Find vehicle, quote, reserve or cancel])
 C --> P([Pay and view invoice])
 C --> H([Read notices, history and leave feedback])
 S[Staff] --> T([Record pickup, return and fleet status])
 A[Admin] --> T
 A --> M([Manage users, fleet, bookings and reports])
 P --> X[Payment simulator]
```
