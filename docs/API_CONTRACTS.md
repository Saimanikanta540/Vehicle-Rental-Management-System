# REST contracts

This file is the REST API reference for all services. Use Postman exclusively for manual checks. Import the [VehicleService collection](../backend/vehicle-service/postman/VehicleService.postman_collection.json) and run its requests in order against the local profile at `http://127.0.0.1:8082`. In Postman, send `GET /actuator/health` at the same base URL to check for HTTP 200 and status `UP`.

Phase 2 implements the six public vehicle operations only. The sole local profile on loopback permits classroom testing without a bearer token. Use the JWT-secured default profile for gateway access. In Phase 4 supply both dates or neither. Search defaults to AVAILABLE, including for local administration. Use the status filter for other states. Registration is normalized to uppercase without spaces or hyphens. Only DELETE with a quoted numeric If-Match can retire inventory. Fleet edits in the secured profile require BookingService.

All public paths below follow /api through the gateway. Rows marked + extend pp. 19–20. JSON uses camelCase. IDs travel as positive decimal strings for browser precision, money as decimal strings with two places, calendar dates YYYY-MM-DD and timestamps RFC 3339 UTC. Require JSON bodies where listed. Reject unknown write fields. GET and PUT return 200 unless shown. POST creates return 201 and Location unless shown. DELETE returns 204. Lists return {items,page,size,total}, zero-based page, size default 20 maximum 100, stable ID tiebreaker. No body for GET or DELETE.

C customer, S staff, A admin, own means subject must match the resource. A has operational oversight. Personal purchases always use the authenticated customer. All require bearer except public rows.

| Method and path | Caller | Input → result |
|---|---|---|
|POST /auth/register|Public|name, email, phone, password → userId, profileStatus (CREATED or PENDING)|
|POST /auth/login|Public|email, password → 200 accessToken, tokenType=Bearer, expiresIn, userId, role|
|GET /users/{id}|Own/A|→ Profile or 202 pending with Retry-After during provisioning|
|PUT /users/{id}|Own/A|name, phone, version → Profile|
|POST /vehicles|A|VehicleInput → Vehicle|
|GET /vehicles|C/S/A|q?, vehicleType?, maxPrice?, pickupDate?, returnDate?, availabilityStatus? → Vehicle page|
|GET /vehicles/{id}|C/S/A|optional paired dates → Vehicle with available for supplied window|
|PUT /vehicles/{id}|A|VehicleInput, version → Vehicle|
|DELETE /vehicles/{id}|A|If-Match version → retire|
|+ PUT /vehicles/{id}/status|S/A|availabilityStatus, version → Vehicle|
|+ POST /bookings/quote|C|Window → 200 Quote|
|POST /bookings|C|Window, expectedDailyRate, currency → Booking|
|GET /bookings/{id}|Own/S/A|→ Booking with handover if present|
|GET /bookings/customer/{id}|Own/A|status? → Booking page newest first|
|PUT /bookings/{id}/cancel|Own/A|reason → Booking|
|+ GET /bookings|S/A|status?, vehicleId?, from?, to? → Booking page by pickup date|
|+ PUT /bookings/{id}/pickup and PUT /bookings/{id}/return|S/A|notes? → Booking with handover|
|+ POST /bookings/{id}/feedback|Own C|rating, comment? → feedback for returned booking|
|+ GET /bookings/reports/summary|A|from, to → counts by current status for pickup dates in [from,to)|
|POST /payments|Own C|bookingId, paymentMethod=SIMULATED → 202 Payment accepted, poll lookup|
|GET /payments/{bookingId}|Own/A|→ Payment or 404 if absent|
|+ GET /payments/{bookingId}/invoice|Own/A|→ Invoice or 409 until issued|
|+ GET /notifications|Authenticated|unread? → subject's Notice page|
|+ PUT /notifications/{id}/read|Own|empty → Notice|

**Deferred account administration.** The proposed GET collection and PUT by ID under `/api/auth/accounts` are absent from AuthService and Gateway routes. Registration Location does not provide a public account lookup. Use GET and PUT `/api/users/{id}` for known profiles only. See [F2](REQUIREMENTS.md#submission-review).

## Phase 6.2 feedback and summary

Use Postman with `{{baseUrl}}` set to `http://localhost:8540`. Send one Bearer token per request. To check downstream enforcement, repeat authorization checks directly on port 8084. Use [startup and Workbench checks](../README.md#phase-62-setup).

### Private feedback

1. Booking 6 is the completed example. Preserve its feedback. For a new submission substitute a different eligible booking ID throughout. Log in as the rental owner and GET `{{baseUrl}}/api/bookings/6` with that substitution. Verify customerId matches the JWT subject, bookingStatus is RETURNED and feedback is absent.
2. POST `{{baseUrl}}/api/bookings/6/feedback` with Content-Type application/json and Idempotency-Key set to a fresh, fixed UUID. Save that value for replay. Example body and illustrative 201 Created response with Location `/api/bookings/6` follow.

```json
{"rating":5,"comment":"Excellent rental experience"}
```

```json
{"rating":5,"comment":"Excellent rental experience","createdAt":"2026-12-18T10:30:00Z"}
```

3. Repeat the identical request with the same key for the original 201 and timestamp. Change the body under that key for 409 KEY_REUSED. A fresh key on a reviewed booking gives 409 FEEDBACK_EXISTS. Two concurrent submissions with different keys on a fresh rental should yield one 201 and one 409.
4. GET `{{baseUrl}}/api/bookings/6` and `{{baseUrl}}/api/bookings/customer/{{userId}}?status=RETURNED` as the owner. The matching booking includes the feedback object. Verify it is absent from staff and admin detail, operational lists and admin history. A different customer sees 404 for the detail and POST.
5. On another eligible rental, `{"rating":1}` is valid. Use fresh keys for negative checks. Missing or non-integer rating, 0, 6, comments longer than 500 characters, supplied customerId or a missing/invalid UUID header give 400. An owned rental before return gives 409 NOT_RETURNED. An unknown ID gives 404. No token gives 401 and STAFF or ADMIN gives 403.

### Admin summary

GET `{{baseUrl}}/api/bookings/reports/summary?from=2026-12-01&to=2027-01-01` with an ADMIN token. Example 200 response with illustrative counts:

```json
{"from":"2026-12-01","to":"2027-01-01","total":7,"counts":{"PENDING_PAYMENT":1,"CONFIRMED":2,"CANCELLED":1,"EXPIRED":1,"PICKED_UP":0,"RETURNED":2}}
```

Compare with Workbench using the same scheduled pickup range. Include December 1, exclude January 1. A pending hold at or past its deadline counts as EXPIRED even before the sweep. The total sums the six counts from one statement. A range without bookings returns 200 with all zeros. Use an empty date range in the data, with from strictly earlier than to. Expect 400 for missing or malformed dates, 422 for equal or reversed dates, 401 without authentication and 403 for CUSTOMER or STAFF. Neither operation emits a Kafka event.

## Phase 6.1 pickup and return

Use Postman through http://localhost:8540 with a single Bearer token per request. Direct BookingService checks use http://localhost:8084. Both PUTs require STAFF or ADMIN, Content-Type application/json and Idempotency-Key with a fixed UUID. Supply a JSON object. Notes are optional, up to 500 characters. Use `{}` to omit them. Never supply a staff ID, payment, status or timestamp.

1. Sign in as CUSTOMER. Follow [booking](#phase-4-booking) with pickup set to **today in Asia/Kolkata** and return tomorrow or later. Save bookingId. Before paying, verify the staff pickup below returns 409. Pay via [checkout](#phase-52-payments). Poll GET `/api/bookings/{{bookingId}}` until CONFIRMED with paymentId. Use fresh keys for each distinct operation.
2. Switch to a STAFF or ADMIN token. PUT `/api/bookings/{{bookingId}}/pickup` with a fresh UUID.

```json
{"notes":"Keys handed to customer"}
```

Expect 200 PICKED_UP, an incremented version and handover.pickupStaffId, pickedUpAt and pickupNotes. Verify replay with the same key and body returns the original response. A changed body under that key or duplicate pickup under a new key returns 409. A customer cancellation after pickup also returns 409.
3. PUT `/api/bookings/{{bookingId}}/return` with another UUID and the staff or admin token.

```json
{"notes":"Keys received"}
```

Expect 200 RETURNED with the original pickup plus returnStaffId, returnedAt and returnNotes. Repeat with the same key for the original response, then a new key for 409. An early or late return uses the actual server time without new charges.
4. Switch back to CUSTOMER. GET `/api/bookings/{{bookingId}}` and GET `/api/bookings/customer/{{userId}}?status=RETURNED`. Check timestamps and absence of staff IDs and notes. GET `/api/notifications` for the return notice. Recheck dated vehicle availability subject to fleet and other reservation constraints. Compare [Workbench records](../README.md#handover-setup).
5. For both PUTs expect 401 without a token, 403 as CUSTOMER, 404 for unknown booking, 400 for malformed input and 409 for a state or pickup-day conflict. Test an early pickup on a confirmed future booking. A frozen, stale or unavailable vehicle blocks pickup. Fleet lookup outages return 503. No pickup occurs on a failed check.

## Phase 5.3 notifications

Use Postman with one Bearer token through http://localhost:8540 or directly at http://localhost:8086. The JWT subject selects the inbox for CUSTOMER, STAFF and ADMIN. There is no user selector. Both requests use an empty body.

1. GET `/api/notifications` returns 200 with items, page, size and total. Defaults are page=0 and size=20. An empty inbox returns `{"items":[],"page":0,"size":20,"total":0}`.
2. GET `/api/notifications?unread=true&page=0&size=10` lists unread notices. Use unread=false for read notices or omit it for both. Newest event time first, then highest notificationId. Invalid page, size outside 1–100 or invalid boolean returns 400.
3. Copy notificationId into the Postman variable notificationId. PUT `/api/notifications/{{notificationId}}/read` returns 200 with the updated notice. Repeat and compare readAt. It remains the first UTC timestamp. No Idempotency-Key is required. The notice disappears from the unread page.
4. A missing or foreign ID returns 404. Missing or invalid JWT returns 401. No creation, broadcast, deletion or bulk read route exists.

Example GET response with one unread receipt (illustrative IDs).

```json
{"items":[{"notificationId":"12","bookingId":"4","notificationType":"PaymentSuccessful","message":"Payment of INR 7500.00 received for booking 4.","createdAt":"2026-12-17T10:30:00Z","readAt":null}],"page":0,"size":10,"total":1}
```

PaymentSuccessful acknowledges payment only. Wait for BookingConfirmed and check the current booking state. See [recovery testing](TESTING_STRATEGY.md#phase-53-notification-checks). Direct health check in Postman is GET `http://localhost:8086/actuator/health`.

## Phase 5.2 payments

Use Postman through http://localhost:8540 with one Bearer CUSTOMER token. Create a new hold using the Phase 4 steps below. Save bookingId. Use a fixed fresh UUID in Idempotency-Key for each new action, and Content-Type application/json.

1. POST `/api/payments` before expiresAt.

```json
{"bookingId":"{{bookingId}}","paymentMethod":"SIMULATED"}
```

Expect 202 with the original Payment result. No amount, status, identity or card fields are allowed (400). Only the owner can pay. Missing or foreign bookings return 404. Ineligible holds or a second key for an existing payment return 409. An unavailable booking lookup returns 503. Retry timeouts using the same key and body. A changed booking under that key conflicts.

2. GET `/api/payments/{{bookingId}}` and GET `/api/payments/{{bookingId}}/invoice` as owner or ADMIN. Expect SUCCESSFUL and the immutable JSON invoice. STAFF gets 403. Foreign customers get 404. Poll GET `/api/bookings/{{bookingId}}` until CONFIRMED with paymentId. A receipt alone never confirms a booking.

   Both GET paths take **bookingId** from the POST response. For bookingId 3 and paymentId 1, use `/api/payments/3` and `/api/payments/3/invoice`. The path `/api/payments/1` looks up booking 1 and returns 404 if its payment is missing or belongs to another customer. The service uses paymentId internally to load the invoice after authorizing the booking lookup. The same path rules apply directly on 8085 and through the gateway on 8540.

3. PUT `/api/bookings/{{bookingId}}/cancel` with a separate UUID and `{"reason":"Plans changed"}`. Expect CANCELLED. Poll payment and invoice for refundStatus REFUNDED. Original paymentStatus remains SUCCESSFUL. A replay of POST returns the original response even after a refund.
4. For a deterministic decline only, start **PaymentService alone** with `.\mvnw.cmd "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--payment.simulate-decline=true" spring-boot:run`. Pay a new hold. Expect 202 FAILED, 409 on invoice and eventual CANCELLED. Restart normally before creating another booking to test success. Never enable VehicleService's unsecured local profile.
5. For delayed delivery, stop BookingService only after a capture has committed but before it consumes success, or use a controlled local broker outage. Verify any receipt processed at or after expiry causes EXPIRED and reversal. Never inject manual events. See the [verification queries](../README.md#payment-setup).

## Phase 4 booking

Use Postman through `http://localhost:8540` with a current CUSTOMER bearer token. Set `vehicleId` to an AVAILABLE vehicle, `userId` to the login subject and `pickup` and `return` to future ISO dates, for example 2027-12-10 and 2027-12-13. Select raw JSON for request bodies.

1. GET `/api/vehicles?pickupDate={{pickup}}&returnDate={{return}}&page=0&size=10` returns an available page. GET `/api/vehicles/{{vehicleId}}?pickupDate={{pickup}}&returnDate={{return}}` returns the vehicle with boolean available. These reads are advisory. A missing date returns 400 and invalid intervals return 422.
2. POST `/api/bookings/quote` with the window below. A quote is read-only. Expect 200 with days, dailyRate, currency and totalAmount or 409 for a blocked window.

```json
{"vehicleId":"{{vehicleId}}","pickupDate":"{{pickup}}","returnDate":"{{return}}"}
```

3. POST `/api/bookings` with a fixed UUID in Idempotency-Key. Set `rate` to the quoted dailyRate. Expect 201 with Location, bookingId, PENDING_PAYMENT and the UTC expiresAt. At INR 2500.00 per day the example totals INR 7500.00.

```json
{"vehicleId":"{{vehicleId}}","pickupDate":"{{pickup}}","returnDate":"{{return}}","expectedDailyRate":"{{rate}}","currency":"INR"}
```

4. Replay the identical request and key for the original 201. A changed body with that key or a new key for an overlapping rental returns 409. A pickup on the previous return date is allowed. GET `/api/bookings/{{bookingId}}` and GET `/api/bookings/customer/{{userId}}?page=0&size=10&status=PENDING_PAYMENT` return detail and history. Foreign customer detail or cancellation returns 404. A foreign history request returns 403. STAFF and ADMIN may GET `/api/bookings?vehicleId={{vehicleId}}&from={{pickup}}&to={{return}}` for pickup dates in [from,to). Only administrators can read another customer's history.
5. PUT `/api/bookings/{{bookingId}}/cancel` with a separate fixed UUID in Idempotency-Key and `{"reason":"Plans changed"}` returns 200 CANCELLED to the owner or admin. Recheck availability. Let another hold expire, verify EXPIRED and retry cancellation with a new key for 409. A pending profile returns 409. An unavailable required service returns 503.

The existing gateway route lb://booking-service allows only these implemented operations. Never send the internal key through Postman.

## Phase 3.4 gateway

Set Postman variable `baseUrl` to `http://localhost:8540`. Use the default VehicleService profile. Wait for API-GATEWAY and the three business services to show UP in Eureka. Send the following requests to `{{baseUrl}}` with the original paths. The gateway preserves paths, query parameters, business headers and downstream status codes.

| Request | Discovery target | Expected result |
|---|---|---|
| POST /api/auth/register | lb://auth-service | No Auth, fresh email, JSON and a UUID Idempotency-Key as below. Expect 201. |
| POST /api/auth/login | lb://auth-service | No Auth, registered email and password. Save accessToken and userId privately. |
| GET or PUT /api/users/{{userId}} | lb://user-service | Bearer token for owner or admin. Use the profile examples below. Another customer's ID returns 403. |
| GET /api/vehicles?q=Creta&page=0&size=10 | lb://vehicle-service | Any of the three roles can browse. Expect 200. |
| POST /api/vehicles | lb://vehicle-service | Customer receives 403. Use an existing admin token and the vehicle collection body and UUID for 201. |
| PUT /api/vehicles/1/status | lb://vehicle-service | Use a real ID, current version, UUID and staff or admin token. Send `{"availabilityStatus":"MAINTENANCE","version":0}`. |

Use Bearer Token `{{accessToken}}` for protected requests. Public registration always creates customers. Use existing privileged accounts for positive staff and admin tests. Missing, malformed and expired tokens return 401. Adding X-Role or X-User-Id cannot grant access. An authenticated GET /internal/accounts/1/access returns 403. Stop VehicleService and repeat the authorized list request to check 503, then restart it and wait for discovery.

For CORS send OPTIONS /api/users/1 with Origin `http://localhost:5173`, Access-Control-Request-Method PUT and Access-Control-Request-Headers Authorization. Expect 200 and the allowed origin. A different unconfigured origin returns 403. Override `CORS_ALLOWED_ORIGINS` with a comma-separated list of trusted origins before gateway startup.

## AuthService in Phase 3.1

In Postman use No Auth and Body → raw → JSON. Define a private local Postman variable named `customerPassword` with at least 12 characters and at most 72 UTF-8 bytes. Use the same value for both requests. Keep credentials and returned tokens out of shared collections.

**POST http://127.0.0.1:8081/api/auth/register**

Add header `Idempotency-Key` with a UUID. Postman's `{{$guid}}` generates a new one per send. For replay testing paste a fixed UUID instead.

```json
{
  "name": "Ravi Kumar",
  "email": "ravi@example.com",
  "phone": "9876543210",
  "password": "{{customerPassword}}"
}
```

Expect 201, Location /api/auth/accounts/{id} and a body such as `{"userId":"1","profileStatus":"CREATED"}`. If UserService has not acknowledged the write, status is PENDING and login still works. Account management routes remain future work. Public signups always create enabled CUSTOMER accounts. Unknown fields including role are rejected with 400. Email is trimmed and lowercased. Repeating the same normalized registration and key returns the same ID and retries any pending profile. A changed request with that key or a duplicate email with a new key returns 409.

**POST http://127.0.0.1:8081/api/auth/login**

```json
{
  "email": "ravi@example.com",
  "password": "{{customerPassword}}"
}
```

Expect 200 with accessToken, tokenType Bearer, expiresIn 900, userId and role. Invalid input returns 400. Unknown email, incorrect credentials and disabled accounts return the same 401. Login is limited to 10 attempts per normalized email and 30 per client IP per clock minute, including successful attempts. Excess requests receive 429 with Retry-After.

For a filter check in Postman, repeat login with valid credentials and Authorization → Bearer Token. A valid token permits the request, while a malformed, expired or previously invalidated token returns 401 before login. Clear Authorization for ordinary login. Both endpoints are public. No separate validation endpoint is exposed.

## UserService in Phase 3.2

Use a new email for the registration example above. After login set private Postman variables `userId` and `accessToken` from the response. Select Authorization → Bearer Token and enter `{{accessToken}}` for both requests.

**GET http://127.0.0.1:8083/api/users/{{userId}}**

Expected 200 for the customer's own profile or an administrator reading any profile. A new profile looks like this:

```json
{"userId":"1","name":"Ravi Kumar","phone":"9876543210","version":0}
```

When the profile is missing and the account is PENDING, GET returns 202 with Retry-After 60. A missing profile with no pending work returns 404.

**PUT http://127.0.0.1:8083/api/users/{{userId}}**

Send Body → raw → JSON with the version from GET:

```json
{"name":"Ravi K","phone":"9123456789","version":0}
```

Expect 200 with the updated profile and incremented version. Repeat GET to check persistence. Supplying an old version returns 409. Unknown fields including role, email, userId or password return 400. Name must be nonblank and at most 100 characters. Phone must contain 7–15 digits.

**Negative and recovery checks in Postman**

- Missing, malformed, expired or incorrectly signed tokens return 401. A disabled account or changed role also invalidates access. Another customer's ID or a STAFF token returns 403. ADMIN can read and edit any existing profile. Neither endpoint changes roles.
- Stop UserService, register a new account and expect 201 PENDING. Login still succeeds. Restart UserService. AuthService scans pending rows 15 seconds after its own startup and 60 seconds after each scan finishes. Alternatively resend the identical registration with its original fixed UUID. Check for one profile, CREATED status and unchanged edits on replay.
- If AuthService is unreachable, UserService returns 503 for validly signed profile requests because it cannot verify live account permissions.

## Phase 3.3 discovery checks

Start [Eureka and the three services](../README.md#start-the-local-registry-and-services). Public URLs, payloads and authorization are unchanged. In Postman, use No Auth to send GET http://localhost:8761/eureka/apps with Accept application/json. Check the three application names, loopback hosts, expected ports and UP status. The registry must contain no credentials, tokens, service keys or private key material. Keep this unauthenticated registry local.

1. Once the dashboard shows all three clients, use the registration request above with a new email and a fixed UUID. Expect 201 CREATED after discovery converges. Login and use the returned token for GET and PUT on the profile. The outbound profile and access checks exercise discovery in both directions.
2. Stop UserService with Ctrl+C. Register a different email with a fresh UUID. Expect 201 PENDING and a working login. Restart UserService. Allow for registry propagation and the next retry cycle. Repeat GET and check in Workbench for CREATED and one profile with the matching ID. An identical registration replay must preserve edits.
3. With an unexpired JWT, stop AuthService. A profile request should return 503 while the caller cannot be verified. Restart AuthService with its original keys. After discovery catches up, the same unexpired token should work.

These discovery checks use direct service ports. Never put the internal shared key in Postman or registry metadata.

## Payload dictionary

- Profile = userId, name, phone, version. Email is the login identifier. AuthService provisions profiles by synchronous REST.
- VehicleInput = vehicleName, vehicleType, registrationNumber, pricePerDay, availabilityStatus. Vehicle adds vehicleId, currency, version. Status is AVAILABLE, MAINTENANCE or RETIRED. Retirement is admin only. Staff cannot undo retirement. Customer list defaults to AVAILABLE. Dates must appear together. Filter conflicts before pagination. Without dates show operational status only.
- Window = vehicleId, pickupDate, returnDate. Quote adds days, dailyRate, currency, totalAmount. Booking adds to Quote bookingId, customerId, bookingStatus, expiresAt, paymentId?, version, optional owner-only feedback and handover? with staff IDs, times and notes. Redact internal staff notes and identifiers for customers.
- Payment = paymentId, bookingId, amount, currency, paymentMethod, paymentStatus, transactionDate, refundStatus?. Invoice = invoiceNumber, paymentId, bookingId, issuedAt, amount, currency and current refundStatus as separate metadata. Notice = notificationId, bookingId, notificationType, message, createdAt, readAt?.
- Trim nonblank text and enforce [column limits](DATABASE_DESIGN.md), valid email, phone of 7–15 digits, positive prices and valid dates. Never accept customerId, computed totals or outcome on purchase. Use [security rules](SECURITY_DESIGN.md) for credentials.

### Example exchange

POST /api/bookings after a quote, using an illustrative future year

```json
{"vehicleId":"1","pickupDate":"2027-12-10","returnDate":"2027-12-13","expectedDailyRate":"2500.00","currency":"INR"}
```

201 with Location /api/bookings/42

```json
{"bookingId":"42","customerId":"7","vehicleId":"1","pickupDate":"2027-12-10","returnDate":"2027-12-13","days":3,"dailyRate":"2500.00","currency":"INR","totalAmount":"7500.00","bookingStatus":"PENDING_PAYMENT","expiresAt":"2027-12-01T10:15:00Z","version":0}
```

## Reliability and errors

Require Idempotency-Key UUID on mutating POSTs except login and on lifecycle PUTs. Booking quotes do not mutate state. Concurrent booking retries wait on the unique key, then replay the completed result or return 409 if the lock remains busy. Same actor, operation and key with identical body returns the original status and resource reference. A different body or concurrent unfinished request returns 409. For versioned edits reject stale versions with 409 or failed If-Match with 412. Use application/problem+json with type, title, status, code, detail, instance, correlationId and optional fieldErrors. Map malformed input to 400, missing/invalid token 401, denied role 403, absent or concealed foreign resource 404, overlap, changed price, duplicate email, expired hold or illegal state 409, invalid date range 422, throttling 429 and dependency outage 503. Include Retry-After for temporary throttling. No stack traces.

## Private contracts outside gateway

- Booking → Vehicle GET /internal/vehicles/{id} returns Vehicle including version. Vehicle → Booking POST /internal/availability with up to 500 numeric vehicleIds, pickupDate and returnDate returns conflicting or blocked IDs. Never call back into Vehicle during this batch read.
- Vehicle → Booking PUT /internal/gates/{id}/freeze with operationId, expectedVersion and blocked returns the operation UUID as token and state or 409. PUT /internal/gates/{id}/finish with token, committed, resultingVersion and blocked returns gate state. Recovery reads Vehicle GET /internal/changes/{operationId} for durable outcome. Replays return recorded outcome.
- Payment → Booking GET /internal/bookings/{id} returns customerId, bookingStatus, totalAmount, currency, paymentId and expiresAt for authorization and reconciliation.
- Auth → User PUT /internal/profiles/{id} takes only name and phone. A new or previously persisted profile returns 204. User → Auth GET /internal/accounts/{id}/access returns enabled, role and profileStatus or 404. Both routes require the X-Profile-Key service credential. Customer and administrator tokens alone cannot invoke them. Never expose these routes through a gateway.
