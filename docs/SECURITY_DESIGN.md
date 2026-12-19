# Authentication and authorization

## Frontend session lifecycle (6.3.4.4)

AuthProvider owns the in-memory session and exposes status, user ID, role, expiry, sign-in, sign-out and a scoped client via useAuth. The token stays inside the provider's session manager. Reload requires sign-in. Only motor-theme persists. Login accepts the Bearer DTO and three approved roles. Decoded sub, role and exp are unverified consistency checks. Use the earlier of exp and the reported lifetime (maximum 900 seconds). The Gateway and services verify RS256 and enforce permissions.

Check expiry on timer, window focus, visibility changes and before protected requests. Abort superseded logins and session-bound requests. A session-specific abort signal identifies the owner of timers and protected 401s. Ignore stale invalidation. A failed public login, 403 or resource 404 does not invalidate the session. Sign-out clears local state and returns home without revoking an issued token on the server. No refresh endpoint exists.

Signed-out protected navigation replaces the location with /login. Keep a recognized pathname in history state. Only /vehicles may also carry a [filtered query](../vehicle-rental-ui/src/routes/search.js). Rebuild it at entry and on return through registration and login. Allow one value per key, no fragments or redirect parameters. Use paired valid ISO dates starting today or later in Asia/Kolkata with return strictly later, q up to 100 and vehicleType up to 50 letters, numbers, spaces or hyphens, positive maxPrice with at most eight integer and two decimal digits, page 0–21474835 and size 1–100. Treat filters as public URL data. Validate again against the signed-in role and [route inventory](ARCHITECTURE.md#react-application). Reject external URLs, unknown paths, malformed IDs and incompatible roles. Fall back to the role home. Wrong-role visits by signed-in users show /forbidden. Expiration adds a sign-in notice.

The client restricts the base to the localhost Gateway and permits only resource paths or the two public authentication POSTs. It strips inherited authorization and internal profile headers. Only protected requests receive the current Bearer token. Normalized errors omit request configuration and bodies. The development showcase cannot create sessions. Browser controls and route guards cannot replace server checks.

### Public forms (6.3.5.1)

Email is trimmed and lowercased, required and bounded to 100 characters. Login sends the original nonblank password. AuthService validates its length and returns the same 401 for unknown, disabled and incorrect accounts. Display generic errors and respect Retry-After. Leaving the form aborts pending login or registration. Cancellation cannot undo a server write.

Registration trims name (required, maximum 100) and phone (7–15 digits). Require a nonblank password with at least 12 Unicode code points and at most 72 UTF-8 bytes using TextEncoder. Confirmation must match exactly and stays local. Do not send roles. Keep the UUID and normalized payload in memory for an explicit identical retry after timeout, network failure or 5xx. Changing submitted values starts a new attempt. Leaving the form loses the replay key. No automatic retries. CREATED and PENDING both lead to a sign-in action without carrying credentials or establishing a session.

## Handover access

Gateway and BookingService require STAFF or ADMIN for both pickup and return. BookingService also enforces method authorization. Only notes are accepted in the handover body. The authenticated JWT subject identifies the operator and server time determines actual handover times. Customer detail and history expose timestamps only. Staff identifiers and notes stay in operational views and are excluded from Kafka.

## Phase 5.3 inbox security

The gateway and NotificationService validate AuthService RS256 tokens, including certificate key ID, issuer, audience, expiry, subject and role. Every permitted role has only its own inbox. Both read tracking and retrieval constrain the SQL lookup to the JWT subject. Foreign and missing notices return the same 404. Clients cannot supply a recipient, message or timestamp. The only anonymous service endpoint is health. No internal service key is required. Kafka producer labels and record keys are validated, but the loopback classroom broker still lacks authenticated identities, TLS and ACLs. Restrict consumer, group and dead-letter access before deploying beyond local development.

## Phase 5.2 payment security

On both 8085 and 8540 the payment and invoice GET paths accept a bookingId. PaymentService checks the stored customer ID against the verified JWT subject unless the role is ADMIN. A missing payment and a different customer's payment both return 404 to avoid disclosing ownership. STAFF receives 403. The payment MySQL suite verified owner, foreign-customer and missing-record lookups. The local walkthrough verified owner access directly and through the gateway.

Gateway and PaymentService independently enforce JWT and role checks. Only CUSTOMER may initiate payment, using the JWT subject and booking owner. Reads are owner or ADMIN. Booking exposes GET /internal/bookings/{id} only to callers presenting the existing service credential on loopback. Gateway denies internal paths. Never forward user-provided payment totals, outcomes or service keys. The local-only decline option changes simulation for the whole PaymentService process. No client refund or confirmation endpoint exists. Kafka has no local TLS or ACLs. A process with broker access can impersonate a producer. Use synthetic data and trusted local clients only. The rules for production isolation below still apply.

## Phase 4 booking security

BookingService applies the same RS256 certificate, kid, issuer, audience, lifetime and role checks as UserService. Quote and creation require CUSTOMER and validate the authenticated profile through UserService, which checks AuthService. BookingService derives the actor from sub and rejects extra write fields. History checks the path ID against the JWT. Foreign customer detail and cancellation are concealed with 404. Staff can view the operations list and individual bookings. Admins can also view customer histories and cancel live pending holds and confirmed bookings before handover. Reads and cancellations trust JWT claims until expiry.

BookingService and VehicleService reuse the existing PROFILE_SERVICE_KEY on private calls. The key must match across all four business services and be at least 32 characters. The bearer token goes only to the customer profile API. Never put the shared key in Postman, Eureka or browser code. The gateway strips X-Profile-Key and denies internal paths. A shared classroom key cannot distinguish individual callers. Keep the services on loopback and isolate the unsecured vehicle profile from integrated fleet data.

## Phase 3.4 gateway and fleet security

Gateway and VehicleService independently verify AuthService RS256 signatures with the existing public certificate. Both require the same key ID, issuer, audience, subject, timestamps, token ID and role checks as UserService. Vehicle browsing requires a bearer token. Staff can change operational status, and only admins can create, edit or retire inventory. Vehicle creation and status retries use the verified subject as the request key owner.

The gateway removes common user, role and shared-key headers. Authorization comes from the signed token. Only the two public POST operations and explicitly authorized business paths can reach a service. UserService retains ownership and live account checks. Fleet permissions reflect token claims until expiry. Immediate fleet revocation and audit records remain future work. The sole loopback local profile permits direct classroom vehicle tests with discovery disabled. Keep it isolated from the gateway.

## Phase 3.2 implementation

AuthService uses BCrypt cost 12 and signs RS256 tokens with the auth alias in a password-protected PKCS12 keystore outside Git. UserService loads only the exported public certificate. Both derive the key ID from the RSA public key thumbprint and validate signature, key ID, issuer auth-service, audience vehicle-rental, timestamps and token ID. Tokens last at most 900 seconds and survive restarts with the same key. The login limiter is local to one process.

UserService uses method security to restrict customers to their own ID and allow administrators to manage profiles. It checks the caller's enabled flag and role with AuthService on each authorized request. STAFF has no profile routes in Phase 3.2. Internal calls use a separate shared high-entropy PROFILE_SERVICE_KEY of at least 32 characters, compared in constant time. Both services bind only to loopback. Never use plaintext HTTP for these credentials across machines.

See [local key setup](../README.md#one-time-rsa-setup). Keep the keystore and shared key private. Replacing the key requires replacing the trusted certificate and restarting all token issuers and verifiers, which invalidates earlier tokens. Managed rotation, mutual TLS, private JWKS distribution, and administrative account management remain future work.

## Identity and trust boundaries

1. Allow registration and login through the gateway. Normalize email, validate fields and hash passwords with Spring Security BCrypt using per-password salts. Benchmark cost starting at 12. Proposed minimum 12 characters and maximum 72 UTF-8 bytes, reject truncation. Reject any signup role and create only CUSTOMER. Provision the initial ADMIN out of band using a controlled single-use operation. Admin grants STAFF. Prevent disabling or demoting the last active admin.
2. Verify credentials and enabled status with generic failure messages. Throttle by IP and normalized account, audit abnormal attempts. Issue short-lived RS256 access JWTs containing immutable sub=userId, role, iss, aud, iat, exp and jti. Proposed lifetime 15 minutes. Only Auth holds the signing key. Publish public keys at a private configured JWKS endpoint with kid rotation and overlap through previous token expiry.
3. React keeps the access token in memory, attaches Authorization Bearer only to gateway requests and clears session on logout, reload or expiry. On 401 prompt for login, on 403 show access denied. No refresh or persistent web storage initially. Local logout leaves a copied token valid until expiry. For immediate disable and role changes require a live internal Auth check of enabled and role for protected requests, fail closed on outage. Cache keys, never authorization decisions. Reassess session revocation requirements before release.
4. Gateway and each service use Spring Security resource server JWT validation filters. Pin algorithm, issuer and audience, validate signature, time bounds and role allowlist, map to ROLE_ADMIN, ROLE_CUSTOMER or ROLE_STAFF. Strip client identity headers. Use method security and check subject against persisted owner before reading or writing. The gateway performs coarse checks. UI guards only control presentation.

## Authorization matrix

| Capability | CUSTOMER | STAFF | ADMIN |
|---|---|---|---|
|Search and vehicle detail|Yes|Yes|Yes|
|Create, edit, retire fleet|No|Status only, no retirement|Yes|
|Profile and inbox|Own|Own where available|Manage profiles, own inbox|
|Account access, roles, reports|No|No|Yes|
|Quote, reserve, pay, rate|Own|No|No impersonation|
|Booking lookup|Own|Operational|All|
|Submit and read feedback|Own returned booking only|No|No|
|Booking summary|No|No|Yes|
|Cancel|Own eligible|No|Eligible bookings|
|Pickup and return|No|Yes|Yes|
|Payment and invoice lookup|Own|No|All|

Administrative access covers operational management. Customer transactions require customer consent. See [operation-level rules](API_CONTRACTS.md). Default deny unspecified methods, routes and roles. The PDF's admin creation example protects POST /api/vehicles without requiring a second URL.

## Deployment safeguards

- Protect all external requests with TLS outside local development. Allow only configured UI origins including http://localhost:5173 locally, necessary methods and headers including Authorization, Content-Type, If-Match and Idempotency-Key. Expose Location, Retry-After and ETag. Handle preflight at gateway. No wildcard credentials.
- Stateless bearer-only API uses no automatically attached authentication cookies. Scope CSRF exemptions to those routes. Before adopting cookies use Secure, HttpOnly, appropriate SameSite and CSRF token validation for mutations. Apply restrictive CSP, escape content and avoid rendering untrusted HTML.
- Keep Eureka, management endpoints, internal routes and broker off public ingress. Allow only required callers using mutual TLS service identities. For account status, allow gateway and business services to call GET /internal/accounts/{id}/access returning enabled and role. Auth checks locally. Broker ACLs follow [event ownership](KAFKA_EVENTS.md).
- Separate migration, application and operator credentials. Inject secrets from protected configuration, rotate and redact them. Never log passwords, tokens, raw payment details or profile payloads. Use simulator references only. Audit role changes, failed access, staff actions and payment transitions with actor and correlation IDs. Define retention and incident access before real data.
