# Verification strategy

## Phase 6.3.5.3 Booking Review

Baseline 150 tests in seven files. Single-worker Vitest passed all 194 in eight files, including 44 new mocked cases for access, route validation, quote races, pricing, confirmation, replay, cancellation of requests, session isolation and expiry. Lint and production build passed. npm audit reported zero vulnerabilities. The 114 backend passes remain historical Phase 6.2 evidence.

Chrome and Edge with mocked Gateway responses passed 24 layout checks across light and dark at 320, 390, 768, 1024, 1280 and 1440 px. At 320 px both opened mobile navigation, accepted Escape and keyboard confirmation, showed a 2 px focus outline and a 56 px action with zero transition under reduced motion. A repeat click produced one creation followed by a current read and payment placeholder navigation. Firefox, formal accessibility certification and pixel comparison remain open.

### Completed and closed with documented verification limitations

The owner reported passing Postman and React creation, idempotency and duplicate prevention, overlap rejection, MySQL persistence, Kafka verification, natural expiry, UI and security checks. The owner confirmed manually creating bookings 7 and 8. Their individual client assignments remain unverified. Neither planned May 2028 interval matched a row.

Earlier read-only inspection found both bookings under customer 5 for vehicle 2 at INR 2,500.00 per day. Both showed PENDING_PAYMENT at inspection, a null payment ID and a successful creation record (201). The timestamps below are UTC. Recorded deadlines do not establish final status.

| Booking | Rental interval | Days | Total INR | Recorded deadline | BookingCreated event ID | Outbox published |
|---|---|---:|---:|---|---|---|
| 7 | 19–22 Dec 2026 | 3 | 7,500.00 | 2026-12-19 17:00:08.075888 | fbac2a1c-c9cd-40e0-98ca-3cb3b388c3e0 | 2026-12-19 16:45:09.003323 |
| 8 | 23–24 Dec 2026 | 1 | 2,500.00 | 2026-12-19 17:02:24.677080 | 73997c92-ec8a-47a2-8ed3-2b5ff67e1575 | 2026-12-19 16:47:25.568874 |

Broker reads on booking-events partition 0 at offsets 2 and 3 matched the respective creation event IDs and booking keys in the outbox. Physical delivery can repeat. Booking 4 retained its confirmed 25–28 December 2027 interval.

The owner explicitly waived further database reconciliation, independent expiry inspection and Kafka verification. Natural expiry is owner-reported only. Final reservation states and BookingExpired events were not independently verified. Live price changes, lost-response recovery and simultaneous creation also remain independently unverified. See [Booking Review architecture](ARCHITECTURE.md#booking-review-6353) for session recovery limits and the payment placeholder boundary.

## Phase 6.3.5.2 vehicle marketplace

Completed and closed following automated verification and owner-reported live acceptance. Clean main baseline 5bd88f1 passed all 123 tests. All 150 tests in seven files passed after implementation with no skips or failures. The 27 new cases use mock adapters or pure calculations. They cover Gateway requests, role checks, dated and undated responses, filters, history, pagination, empty pages, invalid IDs, stale responses, cancellation, errors, exact INR estimates, fallback visuals and the booking navigation boundary. The earlier public flow now checks one login followed by the inventory read. ESLint and build passed without warnings. Audit reported zero vulnerabilities. Vite emitted HTML 0.46/0.30 kB, CSS 23.88/5.95 kB and JS 344.12/112.56 kB raw/gzip. No backend tests ran. The 114 passes belong to Phase 6.2.

Chrome and Edge used browser-level response interception for login and vehicle reads. Each exercised both screens in light and dark at 320, 390, 768, 1024, 1280 and 1440 CSS px with 900 px height (24 per browser, 48 total). No document overflow or unexpected console errors. Checked one/two/three-column grids, dated totals, keyboard pagination, Back/Forward, mobile drawer, visible 2 px focus and reduced motion. These checks do not establish live data or formal accessibility compliance. See [visual limits](MOTOR_DESIGN.md#marketplace-and-vehicle-details-6352).

### Final automated verification by Codex

Lint, production build, audit and Git whitespace checks exited 0. The default npm test run exhausted available Windows memory and lost three workers. Running `npm test -- --maxWorkers=1` completed the full suite with exit 0, seven files, 150 passes, zero failures and zero skips. No tests or dependencies were changed for closure.

### Live acceptance reported by the owner

The owner reported PASS for MySQL Workbench verification, Postman API verification, React frontend integration, UI design, security and failure handling, and final database verification. Codex did not independently execute these live checks during closure.

The live date-availability workflow is covered by the owner's overall API and frontend acceptance. The report does not specify individual dates, vehicles or per-case responses. Live pagination across multiple populated pages and a conflicting future reservation remain individually unconfirmed. No particular vehicle record, including Toyota Fortuner, is assumed present. Automated fixtures cover pagination and unavailable dates. Retain these cases for a live recheck when suitable records exist.

The customer flow reads inventory and details only through Gateway. Operational AVAILABLE alone cannot enable continuation. Current valid dates and explicit dated availability are required. Duration and INR totals are estimates. At the 6.3.5.2 checkpoint, Continue to Booking opened a placeholder. No hold, booking or payment is created.

### Authentication observation

The owner observed a login prompt after pasting a protected URL into the address bar. Source review and routing tests confirm AuthProvider remains mounted across ordinary React Router links and in-app history changes, preserving an unexpired session. A full reload destroys the previous in-memory state. Direct URL navigation that loads a new document and opening a new tab each start a fresh provider without the JWT. Expiration ends the session even without a reload at the earlier of token expiry and the reported lifetime (maximum 900 seconds). Protected pages then require login. Only theme preference persists. Secure persistent authentication is a Phase 7 proposal requiring explicit approval.

Firefox and formal accessibility certification remain unverified. Vehicle photography licensing, model mapping and pixel-level Stitch comparison remain open. See the [design reference](MOTOR_DESIGN.md#marketplace-and-vehicle-details-6352).

## Phase 6.3.4.5 foundation verification

19 December 2026. Clean starting tree at 408c25e (6.3.4.4). All 84 original tests passed before corrections. Scope covers shared controls and routed shells. See the [walkthrough](../README.md#react-frontend), [component and Stitch inventory](MOTOR_DESIGN.md#react-components), [route inventory](ARCHITECTURE.md) and [deferred workflows](IMPLEMENTATION_PLAN.md#phase-635-customer-frontend).

| Check | Result | Evidence |
|---|---|---|
| 6.3.4.1 setup | PASS | Locked clean install, scripts, ignored output, strict development port 5173 and local Gateway 8540. |
| 6.3.4.2 design system | FIXED AND VERIFIED | F03 below. Reviewed palette, type, spacing, radii, nine component categories, theme switch, text status mappings, loading, skeleton and empty states against native Stitch system and 22 HTML references. Inter and Manrope loaded locally with OFL notices retained in source. |
| Theme lifecycle | PASS | Chrome emulated dark initialization, manual switch, reload, route continuity and native color scheme. Component tests cover storage failure and sign-out. Layout effect applies theme before React paint. System preference is sampled on initialization only. |
| 6.3.4.3 shells | FIXED AND VERIFIED | F01 and F02 below. Five responsive presentations and six showcase modes. |
| 6.3.4.4 routes | PASS | MemoryRouter covers 28 destinations, invalid IDs, anonymous redirects, role boundaries, notifications, nested highlighting, titles, focus, forbidden and unknown states. Customer Lookup is known-ID only. |
| Sessions and transport | PASS | Static review and mock evidence below. |
| 6.3.4.5 release checks | PASS | Clean lint, tests, build, audit, bundle scan, independent SPA preview and Git whitespace check. |
| Production features, live CORS, service authorization, integration, Playwright and deployment | DEFERRED BY DESIGN | No live requests or backend tests. 114 prior backend passes belong to Phase 6.2. |
| Screenshot comparison | BLOCKED | Individual Stitch screenshots unavailable through MCP. HTML comparison only. Original ZIPs were not independently inspected. |
| Firefox, independent engine, native zoom, physical touch, assistive technology and full visual equivalence | NOT VERIFIED | Firefox unavailable locally. Owner walkthrough pending. |

### Defects

| ID and severity | Reproduction and cause | Correction and evidence | Status |
|---|---|---|---|
| F01 Medium | At 320 px open Admin or Staff. The text account control widened the document to 329 or 325 px. | WorkspaceLayout uses an icon below 26rem with accessible text. Both now fit 320 px. Chrome and Edge opened and dismissed Account. | FIXED AND VERIFIED |
| F02 High | Open mobile navigation then widen to desktop. CSS hid an open modal, leaving the page inert. | MobileNavigation listens for resize only while open and closes a hidden drawer. Modal falls back to main when focus cannot return to the trigger. Layout test covers visible and hidden cases. Chrome and Edge restored main on customer, admin and staff resize. | FIXED AND VERIFIED |
| F03 Medium | Press dark tertiary Learn more on the showcase card. Compositing at 80% opacity lowered normal text to 4.40:1. | Raised the local active token to 85%. Recalculated 4.79:1 from rendered colors. | FIXED AND VERIFIED |

### Browser and accessibility evidence

Headless Chrome 158 and Edge 159 both use Chromium. Both exercised startup, direct protected paths, history, missing pages, theme switching and reload, modal background blocking, Escape and focus return, arrow selection, drawer navigation, resize and account dismissal. No application console errors observed. Browser keyboard events were automated. Manual review remains with the owner.

Chrome development measurements below cover both light and dark in each cell. All 60 combinations matched the selected mode and theme without horizontal document overflow. Edge received representative checks only.

| Width in CSS px | Public | Customer | Authentication | Admin | Staff |
|---|---|---|---|---|---|
| 320 | PASS | PASS | PASS | PASS | PASS |
| 390 | PASS | PASS | PASS | PASS | PASS |
| 768 | PASS | PASS | PASS | PASS | PASS |
| 1024 | PASS | PASS | PASS | PASS | PASS |
| 1280 | PASS | PASS | PASS | PASS | PASS |
| 1440 | PASS | PASS | PASS | PASS | PASS |

Customer header measured 65 px including divider, workspace 64 px, desktop sidebar 256 px, customer maximum 1280 px and auth column 448 px. At 320 px a 289 px table scrolled within 229 px. A long staff label fit the 286 px drawer. Long titles reflowed at 640 × 410 CSS px with device scale 2, a proxy for 200% zoom. Space opened navigation and Escape restored its trigger. Reduced motion yielded a zero-second button transition.

Static and component review covered headings and landmarks, skip target, labeled inputs and error links, current navigation, tab order, text statuses, table headers and captions, wrapping footer and 40–44 px navigation controls. Browser focus outline measured 2 px. Representative WCAG AA ratios from computed colors follow. Use 4.5:1 for ordinary text and 3:1 for large text and necessary boundaries. Pressed values model opacity over the actual parent surface. This is a sample, without certification.

| Pair | Light | Dark |
|---|---:|---:|
| Design system heading / background | 17.32 | 17.33 |
| Open dialog text / primary | 7.06 | 6.72 |
| Confirmed text / badge | 8.65 | 10.87 |
| Input boundary / surrounding surface | 5.77 | 6.73 |
| Pressed Learn more / card | 5.15 | 4.79 |

### Regression and production evidence

Vitest passed 90 of 90 in five files, zero skipped or failed. App 5, Controls 8, Layouts 12, Routing 39 and client 26. Six additions cover drawer resize, all three role catalogues, earlier expiry and identity consistency, and late success after session abort with a caller signal. The login test also checks inherited header removal and timeout. jsdom uses a local dialog mock. Browser checks exercise native dialogs.

Unit and rendered fixture checks cover positive user IDs, matching roles and subjects, expiry capped at 900 seconds, timer, focus and visibility checks, replacement races, logout, reload and path-only returns. Only the theme persists. Decoding does not verify signatures. Services remain authoritative for identity, ownership and permissions.

Axios adapters and source review cover local Gateway resource restrictions, public auth without Bearer, protected session validation, cancellation, stale 401 isolation, preserved 403 sessions, ETag, If-Match, registration UUID and CREATED/PENDING. Checked normalized 400/401/403/404/409/412/422/429/500/503, network, timeout and cancellation paths. No raw request config in normalized errors or automatic mutation retries. Review found no new dependency need, persistent login, sensitive logging or showcase authentication path.

Clean install, lint (zero warnings or errors), tests, build (zero warnings) and audit (zero vulnerabilities) exited 0. Vite emitted HTML 0.46/0.30 kB, CSS 20.94/5.50 kB and JS 316.59/104.09 kB (raw/gzip), plus Manrope 24.53 and Inter 48.36 kB. Relative to 6.3.4.4, HTML was unchanged, CSS grew 0.33 kB and JS 0.64 kB (0.18 gzip) with the compact icon, responsive utilities and drawer lifecycle.

In both browsers the separate preview served JS, CSS and fonts with HTTP 200, handled direct routes, redirected /staff to /login and showed Page not found at /dev/showcase without a selector. Generated JS scan found no selected showcase, fixture or private-key markers. No tracked build outputs. Development and preview servers were stopped.

## Phase 6.3.4.4 routing and sessions

19 December 2026. All 84 Vitest tests passed in five files (24 retained and 60 new, zero failures or skips). ESLint was clean, production build passed and npm audit reported zero vulnerabilities. MemoryRouter, test-only synthetic tokens and Axios adapters exercise session replacement, expiry, cancellation, role boundaries, return paths, authentication payloads, registration replay headers and failure handling. No live API calls or backend tests. The 114 backend passes remain historical Phase 6.2 evidence.

Headless Chrome checked development public, login, registration and missing-page placeholders in both themes at 390 and 1440 px. Verified protected direct redirects, history, title and focus changes, mobile navigation, saved theme and development preview access. No unexpected console errors observed. Production preview rejected /dev/showcase, displayed /forbidden and redirected /staff to /login. Bundle inspection found no showcase selector or test fixture markers. Source review found no persistent JWT storage, credential logging, internal service URLs or automatic retries. Live sign-in, role enforcement by services, CORS and feature workflows remain unverified.

## Phase 6.3.4.3 layouts

19 December 2026. Vitest passed all 24 tests in three files (13 retained, 11 new, zero failed or skipped). ESLint, production build, npm audit (zero reported vulnerabilities) and Git whitespace checks passed. Tests cover composition, navigation separation, selection, themes and disclosures. They do not prove authorization.

Headless Chrome exercised five layouts in light and dark at 390, 768, 1280 and 1440 px. No document overflow or console errors observed. Checked header and sidebar geometry, active colors, theme persistence, drawer background blocking, selection, Escape and focus return, account keyboard access and skip target. A temporary long staff title wrapped at 390 px. Compared against [Stitch HTML](MOTOR_DESIGN.md#layout-references), without pixel comparison or cross-browser certification. Repeat the [preview walkthrough](../README.md#react-frontend) before approval.

## Phase 6.3.4.2 showcase

19 December 2026. Clean npm install, ESLint (zero warnings or errors), Vitest (13 passed in two files, no skips or failures), production build and npm audit (zero reported vulnerabilities) passed. jsdom uses dialog method stand-ins. Headless Chrome on localhost:5173 independently verified native modal background focus blocking, Tab movement, Escape, trigger focus restoration, keyboard tab selection and dark preference after reload. Both fonts loaded. Both themes at 390, 768 and 1440 px had no document overflow or observed console errors. Display headings measured 32/38 px on mobile and 48/56 px at the other widths. Focus had a 2 px outline. Primary button text contrast was 7.06:1 light and 6.72:1 dark.

Compared with Stitch manifest and HTML for C01, C02, C04, C06, A02, A07, S04, X01 and X02 in both themes. No individual Stitch screenshots, pixel equivalence claim, full accessibility certification or backend coverage. Repeat the [showcase walkthrough](../README.md#react-frontend) before approving layouts.

## Phase 6.2 checks

**Completed December 18, 2026.** The closure review inspected all 114 individual cases and suite totals in 15 Surefire XML files written between 16:33 and 16:38 IST. No module source, test, resource or POM was newer than its earliest report. The review used the existing reports without rerunning Maven.

|Module|Reports|Tests|Passed|Failures|Errors|Skipped|
|---|---:|---:|---:|---:|---:|---:|
|BookingService|3|44|44|0|0|0|
|VehicleService|4|15|15|0|0|0|
|PaymentService|3|18|18|0|0|0|
|NotificationService|4|21|21|0|0|0|
|API Gateway|1|16|16|0|0|0|
|Total|15|114|114|0|0|0|

The 104-case baseline gained six HTTP cases, three Booking MySQL cases and one gateway case. All 20 previously skipped Booking MySQL tests passed, including concurrent feedback with one winner, private persistence and replay, and summary grouping with elapsed holds, zero counts and both pickup boundaries. The standard gateway target contained the executable JAR with Spring Boot launcher and gateway security class, plus its original JAR after the gateway tests. The prior packaging lock did not block this build.

**Owner-reported Postman and MySQL Workbench results.** The owner retrieved booking 6 as RETURNED, submitted feedback and confirmed exactly one database row. An identical retry replayed the successful response. Changed input under the same key and a duplicate under a new key were rejected. Validation rejected invalid, fractional and missing ratings, an oversized comment and a supplied customer ID. Cross-customer, ADMIN, STAFF, unauthenticated and pre-return submissions were rejected. Feedback appeared in the owner's detail and history and stayed hidden from unauthorized viewers.

The owner verified that ADMIN received all six counts, their sum matched the total and the report matched MySQL. The pickup range included the start and excluded the end. A range without matches returned zeros. CUSTOMER, STAFF and unauthenticated requests were denied. Missing, malformed, equal and reversed dates were rejected. These live checks were not repeated during closure. Earlier Kafka and payment recovery limitations remain open.

## Phase 6.1 handover checks

**Automated evidence.** The December 18, 2026 closure review checked suite totals and individual test cases in 15 local Surefire XML reports from 15:07 to 15:14 IST. The 91-test Phase 5 baseline plus 13 new tests matches the 104 cases found. The review used existing reports without rerunning Maven.

|Module|Tests|Passed|Failed|Errors|Skipped|
|---|---:|---:|---:|---:|---:|
|BookingService|35|35|0|0|0|
|VehicleService|15|15|0|0|0|
|NotificationService|21|21|0|0|0|
|PaymentService|18|18|0|0|0|
|API Gateway|15|15|0|0|0|
|Total|104|104|0|0|0|

HTTP and unit checks covered operator access, transition guards, local date boundaries, active possession and redaction. Booking tested a simulated failed send followed by publication to the real isolated test topic with mocked storage. Notification tested return consumption with a real broker and mocked persistence.

The latest reports include all 38 previously skipped database-dependent tests. Coverage includes concurrent pickup and return, rollback and retry, overdue possession, cancellation restrictions, availability after return, UTC persistence, one notice per replayed return and protection against stale vehicle updates.

**Owner-reported manual verification.** The owner completed the Postman and MySQL Workbench checklist for booking 6, including CONFIRMED → PICKED_UP → RETURNED, role enforcement, idempotent replay, cancellation rejection after pickup, persisted handover details, notification delivery and Kafka outage recovery. These live observations were not independently repeated during closure.

**Recovery retest.** For a controlled outage exercise after pickup, stop Kafka with `docker compose stop kafka`, return the vehicle and check RETURNED plus an unpublished outbox row. Run `docker compose start kafka` and verify eventual publication, one notice and the latest return with fleet status unchanged. Do not delete volumes. Advanced crash and dead-letter scenarios below remain open.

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

## Phase 5.3 notification checks

The [14 Surefire XML reports](IMPLEMENTATION_PLAN.md#phase-53-implementation--2026-12-18) confirm 91/91 passes across five applications, with zero failures, errors or skips. BookingService passed all 26 tests, including the 13 previously skipped MySQL cases.

Follow [Notification setup](../README.md#notification-setup) for the isolated MySQL and broker opt-ins. NotificationHttpTest uses a mocked decoder and repository. NotificationConsumerTest verifies eight messages, recipients, malformed envelopes, receipt separation and propagation of temporary database errors. NotificationMySqlTest uses notification_db_test with live listeners disabled. It covers transaction rollback, replay, concurrent duplicates, event-time ordering, UTC storage, filtering, repeated reads and owner isolation.

NotificationKafkaTest uses a real Spring Kafka container, isolated test topics and a mock repository. It stops the listener, publishes while offline, restarts the same group and checks replay, a sanitized dead letter and continued delivery. This verifies broker recovery separately from MySQL persistence. No test publishes to booking-events or payment-events.

### Reported local verification and repeatable walkthrough

The owner reported successful historical event consumption, notice generation, owner-only retrieval, pagination, unread filtering, stable read timestamps, MySQL persistence, duplicate prevention, recovery after downtime and routing through Eureka and the gateway. All 20 notification tests passed in the [XML reports](IMPLEMENTATION_PLAN.md#phase-53-implementation--2026-12-18).

The automated Kafka test uses mocked storage and the MySQL tests disable live listeners. The reports do not independently demonstrate a process crash between database commit and offset acknowledgement, exhausted database retries followed by live dead-letter repair and replay, or full return delivery through both persistent consumers.

1. Start all services and wait for both consumer groups to catch up. Check [Postman](API_CONTRACTS.md#phase-53-notifications) as the booking owner. Existing notices depend on retained history.
2. Stop only NotificationService with Ctrl+C. Create and pay a fresh booking through the gateway. Confirm checkout succeeds and GET /api/bookings/{bookingId} reaches CONFIRMED while the inbox is offline.
3. Restart NotificationService. Check that group lag returns to zero and Workbench shows one notification per event ID. Expect BookingCreated, PaymentSuccessful and BookingConfirmed for this booking without assuming cross-topic arrival order. Verify the receipt never says confirmed.
4. Read one notice twice and compare timestamps. Filter by unread, try another account and verify a foreign read returns 404. Restart again and confirm the same records and timestamps remain. Check cancellation and refund notices for a paid cancellation. No manual offsets or fabricated events are needed.

## Phase 5.2 payment checks

Use [Payment setup](../README.md#payment-setup). PaymentHttpTest and BookingHttpTest mock persistence and JWT decoding. They exercise real local HTTP and simulated peers. EventRelayTest uses mocked storage and a failed then acknowledged Kafka send. With -Dtest.kafka=true it also runs a real broker send to test-phase52-events and reads back the exact envelope twice with separate consumers. It does not prove production group offset recovery. Database suites disable live relay, reconciliation and listener startup. PaymentMySqlTest uses real transactions with mocked Booking and Kafka. BookingMySqlTest applies records directly, including concurrent cancellation and expiry. Test schemas retain synthetic records.

|Scenario|Automated evidence|Local verification and remaining work|
|---|---|---|
|Checkout and retrieval|Payment HTTP and MySQL tests passed, including distinct booking and payment IDs, owner access, foreign access, missing payments and simultaneous requests.|Owner verified successful checkout, both lookup paths, invoice, replay and duplicate prevention.|
|Definitive decline|The simulator test verified FAILED, PaymentFailed and no invoice. Booking MySQL verified that PaymentFailed cancels the hold and releases the dates.|A live decline through Kafka, rejection of another charge and successful rebooking have not been independently verified.|
|Late success|Expired payment rejection passed. In Booking MySQL, expiry racing delayed success produced EXPIRED, one BookingExpired, one RefundRequested and no BookingConfirmed.|The owner verified recovery within the hold. Delivery after expiry through live Kafka and completion of the compensating reversal remain unverified.|
|Cancellation versus success|The Booking MySQL race ended CANCELLED with one RefundRequested. Payment MySQL separately verified concurrent refund deduplication and replay.|The owner verified confirmed cancellation and automatic refund sequentially. A simultaneous cross-service race through live Kafka remains unverified.|
|Broker outage and replay|MySQL outbox recovery with mocked Kafka and isolated real broker publication and reread passed.|Owner verified durable pending publication and automatic confirmation after broker restart. Consumer group restart after database commit but before offset commit remains unverified.|
|Dead letters|Invalid envelope rejection passed with mocked persistence. No automated end-to-end DLT test.|Verify retry exhaustion, sanitized DLT acknowledgement, progress to the next valid record and controlled replay after repair. Also verify reconciliation when a refund request is missing.|

All 70 tests passed across [10 Surefire reports](IMPLEMENTATION_PLAN.md#phase-52-implementation--2026-12-17). The additional live scenarios above are outside those automated counts. Use isolated topics for fault injection. Never send automated fixtures to development business topics.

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

## Phase 6.3.5.1 public screens

19 December 2026. Clean baseline 3147111 passed 90 tests before implementation. The existing cases remain, with public page titles updated. Vitest passed 123/123 across six files, zero failed or skipped. The 33 new cases exercise public search, filter bounds, redirects, form validation, duplicate submission, cancellation, error states, Unicode and byte limits, UUID replay after network failure, timeout and 503, changed payload, duplicate rejection and both profile outcomes. Tests use MemoryRouter and Axios adapters. ESLint and Vite passed without warnings. Audit found zero vulnerabilities. HTML 0.46/0.30 kB, CSS 23.04/5.85 kB and JS 331.46/109.16 kB raw/gzip. No backend test execution.

Chrome and Edge each loaded /, /login and /register in both themes at 320, 390, 768, 1024, 1280 and 1440 CSS px (36 combinations each, 900 px height). No document overflow, missing forms or unexpected console errors. Checked empty submission focus, password visibility, dark preference on reload and keyboard outline. Temporary screenshots stayed outside Git. A separate Chrome interception of 503 responses at 320 px showed disabled submit buttons while pending and readable failures with explicit registration retry. Only the expected negative requests produced network errors. See [design limitations](MOTOR_DESIGN.md#public-screens-6351).

### Earlier live customer checks by Codex

Reused the local running stack in [README](../README.md#react-frontend). Automated Chrome browser interactions used the actual forms on localhost:5173. Auth requests targeted localhost:8540/api only. No inventory calls. No manual REST client was used.

| Case | Evidence |
|---|---|
| Anonymous dated SUV search | Redirected to login. Preserved both dates and type through registration and login. |
| Register a disposable customer | OPTIONS 200, POST 201 with Idempotency-Key, CREATED profile notice, explicit sign-in required. |
| Wrong password and duplicate registration | Login 401 and registration 409 with safe error messages. |
| Customer login | OPTIONS 200, POST 200, /vehicles with the original search. No auth data observed in local or session storage. |
| Role and lifecycle | Sign-out returned home. Protected /admin redirected to login. Customer login fell back to /vehicles. Staff route showed /forbidden. Reload required sign-in. |

### Owner-reported manual acceptance

The owner confirmed all of the following passed. Codex did not independently repeat these manual checks.

| Area | User-verified result |
|---|---|
| Visual review | Landing, login and registration passed light and dark theme and mobile responsiveness checks. |
| MySQL Workbench | Customer account verified in auth_db and corresponding profile verified in user_db. |
| Live sign-in and expiration | Administrator reached /admin, staff reached /staff and a real JWT session expired after 900 seconds. |
| Postman registration | Fresh customer registration succeeded. Identical replay with the same Idempotency-Key returned the same account ID. Changing the payload with that key returned HTTP 409. |
| Postman login | Correct credentials returned HTTP 200 and incorrect credentials returned HTTP 401. |

### Final verification and closure

Phase 6.3.5.1 closed on 19 December 2026. Codex reran lint, Vitest, production build, npm audit and Git whitespace checks. All exited 0. All 123 tests passed across six files with zero failures or skips. Lint and build reported no warnings. Audit reported zero vulnerabilities. The 114 backend passes remain historical Phase 6.2 evidence. No backend tests were rerun.

PENDING provisioning and rate limiting were exercised only with mocks. Firefox and formal accessibility certification remain unverified. Stitch screenshots were unavailable. The [temporary SVG](MOTOR_DESIGN.md#public-screens-6351) remains pending licensed photography and a final rendered comparison.
