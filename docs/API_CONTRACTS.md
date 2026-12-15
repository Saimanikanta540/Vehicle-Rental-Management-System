# REST contracts

This file is the REST API reference for all services. Use Postman exclusively for manual checks. Import the [VehicleService collection](../backend/vehicle-service/postman/VehicleService.postman_collection.json) and run its requests in order against the local profile at `http://127.0.0.1:8082`. In Postman, send `GET /actuator/health` at the same base URL to check for HTTP 200 and status `UP`.

Phase 2 implements the six public vehicle operations only. The sole local profile on loopback permits classroom testing without a bearer token. All other profiles deny vehicle access. Date filters are rejected with 400 until BookingService is integrated. Search defaults to AVAILABLE, including for local administration. Use the status filter for other states. Registration is normalized to uppercase without spaces or hyphens. Only DELETE with a quoted numeric If-Match can retire inventory. Private fleet coordination contracts remain planned.

All public paths below follow /api through the gateway. Rows marked + extend pp. 19–20. JSON uses camelCase. IDs travel as positive decimal strings for browser precision, money as decimal strings with two places, calendar dates YYYY-MM-DD and timestamps RFC 3339 UTC. Require JSON bodies where listed. Reject unknown write fields. GET and PUT return 200 unless shown. POST creates return 201 and Location unless shown. DELETE returns 204. Lists return {items,page,size,total}, zero-based page, size default 20 maximum 100, stable ID tiebreaker. No body for GET or DELETE.

C customer, S staff, A admin, own means subject must match the resource. A has operational oversight. Personal purchases always use the authenticated customer. All require bearer except public rows.

| Method and path | Caller | Input → result |
|---|---|---|
|POST /auth/register|Public|name, email, phone, password → userId, profileStatus=PENDING|
|POST /auth/login|Public|email, password → 200 accessToken, tokenType=Bearer, expiresIn, userId, role|
|GET /users/{id}|Own/A|→ Profile or 202 pending with Retry-After during provisioning|
|PUT /users/{id}|Own/A|name, phone, version → Profile|
|+ GET /auth/accounts|A|role?, enabled? → Account page|
|+ PUT /auth/accounts/{id}|A|role, enabled, version → Account|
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

Expect 201, Location /api/auth/accounts/{id} and a body such as `{"userId":"1","profileStatus":"PENDING"}`. The account ID is available immediately. Account management routes and profile provisioning are future work. Name and phone remain pending in AuthService until then. Public signups always create enabled CUSTOMER accounts. Unknown fields including role are rejected with 400. Email is trimmed and lowercased. Repeating the same normalized registration and key returns the same ID. A changed request with that key or a duplicate email with a new key returns 409.

**POST http://127.0.0.1:8081/api/auth/login**

```json
{
  "email": "ravi@example.com",
  "password": "{{customerPassword}}"
}
```

Expect 200 with accessToken, tokenType Bearer, expiresIn 900, userId and role. Invalid input returns 400. Unknown email, incorrect credentials and disabled accounts return the same 401. Login is limited to 10 attempts per normalized email and 30 per client IP per clock minute, including successful attempts. Excess requests receive 429 with Retry-After.

For a filter check in Postman, repeat login with valid credentials and Authorization → Bearer Token. A valid token permits the request, while a malformed, expired or previously invalidated token returns 401 before login. Clear Authorization for ordinary login. Both endpoints are public. No separate validation endpoint is exposed.

## Payload dictionary

- Profile = userId, name, phone, version. Account = userId, email, role, enabled, version. Email is the login identifier. Registration will queue profile creation once messaging is integrated. A missing profile without pending registration is 404.
- VehicleInput = vehicleName, vehicleType, registrationNumber, pricePerDay, availabilityStatus. Vehicle adds vehicleId, currency, version. Status is AVAILABLE, MAINTENANCE or RETIRED. Retirement is admin only. Staff cannot undo retirement. Customer list defaults to AVAILABLE. Dates must appear together. Filter conflicts before pagination. Without dates show operational status only.
- Window = vehicleId, pickupDate, returnDate. Quote adds days, dailyRate, currency, totalAmount. Booking adds to Quote bookingId, customerId, bookingStatus, expiresAt, paymentId?, version, handover? with staff IDs, times and notes. Redact internal staff notes and identifiers for customers.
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

Require Idempotency-Key UUID on mutating POSTs except login and on lifecycle PUTs. Same actor, operation and key with identical body returns the original status and resource reference. A different body or concurrent unfinished request returns 409. For versioned edits reject stale versions with 409 or failed If-Match with 412. Use application/problem+json with type, title, status, code, detail, instance, correlationId and optional fieldErrors. Map malformed input to 400, missing/invalid token 401, denied role 403, absent or concealed foreign resource 404, overlap, changed price, duplicate email, expired hold or illegal state 409, invalid date range 422, throttling 429 and dependency outage 503. Include Retry-After for temporary throttling. No stack traces.

## Private contracts outside gateway

- Booking → Vehicle GET /internal/vehicles/{id} returns Vehicle including version. Vehicle → Booking POST /internal/availability with vehicleIds and paired dates returns conflicting IDs. Never call back into Vehicle during this batch read.
- Vehicle → Booking PUT /internal/gates/{id}/freeze with operationId, expectedVersion and proposed change returns token or 409. PUT /internal/gates/{id}/finish with token, committed, resultingVersion and blocked returns gate state. Recovery reads Vehicle GET /internal/changes/{operationId} for durable outcome. Replays return recorded outcome.
- Payment → Booking GET /internal/bookings/{id} returns customerId, bookingStatus, totalAmount, currency, paymentId and expiresAt for authorization and reconciliation. User → Auth GET /internal/accounts/{id}/provisioning returns existence and registration event ID for pending lookup. Use mutually authenticated identities and the same error conventions.
