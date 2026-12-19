# Decision register

## Phase 6.3.3 frontend scope

Approved 18 December 2026 for the current university project. These choices refine the [existing requirements](REQUIREMENTS.md) without changing the PDF or authorizing implementation.

- MOTOR remains the working brand. Use native Google Stitch MCP directly and skip Figma. Preserve the [compact reference](MOTOR_DESIGN.md) and original exports separately. Use approved local photography with a neutral fallback. No backend image storage.
- Follow the [React architecture](ARCHITECTURE.md#react-application) and adapt the desktop designs for tablet and mobile. Keep the landing page public and require authentication for live inventory.
- Preserve all six services and current contracts. For Q2, defer the account directory, role changes and enable/disable operations. Limit administrator user management to known-ID customer profile lookup and editing. Review F2 before submission.
- Keep Q4–Q5 simulated settlement, asynchronous booking confirmation, refund reconciliation and rebooking after definitive failure. Present Q8 booking counts with accessible tables and simple CSS visualizations.
- Use Vitest and React Testing Library for frontend tests. Introduce Playwright during browser integration testing. Follow the [separate foundation checkpoints](IMPLEMENTATION_PLAN.md#phase-634-foundation).

The owner accepted the Phase 1 baseline and Q1–Q10 defaults for the classroom prototype on 2026-12-15. The original questions below preserve the scope of that decision. Production policies remain open. Dependencies refer to [implementation phases](IMPLEMENTATION_PLAN.md).

## Source reconciliation

| ID | Evidence | Resolution and consequence |
|---|---|---|
|D1|pp. 2–5, 33|Six business deployables plus two infrastructure apps. Booking owns pickup and return. Payment has no human role. No extra reporting or handover service.|
|D2|pp. 7–9,14–15|The shared database is a demonstration. Split users into credentials and profiles, maintain common user ID. Use exact BigDecimal and DECIMAL instead of sample double. Migrations replace automatic updates.|
|D3|pp. 10–11,32–33|Both pending and confirmed reservations exclude overlaps despite the shorter demo wording. Add unreturned rentals. Serialize by vehicle with a durable gate. This adds coordination but covers even empty reservation sets.|
|D4|pp. 1,25–26,33|Customer confirmation starts a hold. BookingCreated acknowledges pending payment. Only BookingConfirmed communicates a binding reservation. Adopt the optional transactional outbox for reliability.|
|D5|pp. 11–18,22–24,29–31|Build Vehicle first locally under test security. Complete search after Booking. Preserve /api paths, use gateway for the integrated UI, paginate list responses and keep tokens in memory.|
|D6|pp. 5–6,12,27,36 and user request|React with Vite, Java 21 and per-app Maven Wrapper. No global Maven, shared parent checkout requirement or automatic push.|

## Phase 5.3 implementation decisions

Q6 uses a persistent in-app inbox only. The single recipient is the event customer. All roles see only their own records. An omitted unread filter includes both states, true selects unread and false selects read. A conditional update preserves the first read time without a request key. The unique event ID is the deduplication record. Each notification consumer has its own group and dead-letter destination to avoid mixing failures with payment processing.

## Phase 5.2 implementation decisions

- Keep the approved bookingId lookup contract for payment and invoice. Never fall back to paymentId when lookup fails because the same number can identify an unrelated booking.
- Map UTC DATETIME values directly in Booking and Payment. Keep Asia/Kolkata for the rental calendar and use database UTC for hold eligibility.
- Retain Q4 and Q5. A committed charge can await delivery during an outage. Booking decides eligibility at processing time. A late success requires reversal. Retry an uncertain HTTP response with the original key. Rebook after a definitive decline.

## Phase 4 scope and assumptions

The owner requested booking and availability through the existing contracts (pp. 10–11, 19–20, 32–33). Dated vehicle search and detail supply public availability. There is no additional public booking availability URL. Q3 and Q4 apply to unpaid holds. The Phase 4 request explicitly defers confirmations, paid cancellations, refunds and messaging. The Phase 1 event plan still defines Phase 5 behavior. No synthetic payment events are used.

A retrieved PENDING profile is insufficient to reserve. Return 409 until profile creation succeeds. For matching idempotency keys a concurrent writer waits for the first transaction, then returns the stored response. A changed payload conflicts. Quote is read-only. Fleet coordination uses the operation UUID as its unique freeze token.

## Phase 3.4 local port override

The project owner selected port 8540 for the gateway to avoid a conflict with Jenkins. Use this base port for the gateway integration described on pp. 22–24 and 29–31. Existing service ports stay unchanged.

## Open policy choices

Each row states a classroom default and its implementation gate. Unspecified capabilities remain open scope.

| ID / gate | Question | Proposed default and impact |
|---|---|---|
|Q1 / 2|Single branch, currency, timezone, rate precision, scheduled downtime?|Single fleet, INR, Asia/Kolkata business dates, two decimals. Maintenance blocks the whole vehicle and cannot displace live allocations. Date-specific downtime would need interval records.|
|Q2 / 3|Account verification, reset, deletion, profile fields, role provisioning and session persistence?|Email login, name and phone, admin enable/disable and role changes. No self-service reset, verification or deletion until specified. Re-login on reload.|
|Q3 / 4|How long to hold, what dates and how to price?|15 minutes from creation, reject past pickup, at least one day, no additional duration cap beyond amount bounds. Snapshot daily price, no fees, deposits, taxes, promotions or insurance. No license or age eligibility rules supplied.|
|Q4 / 4|When may customers cancel or reschedule? What if payment arrives late?|Allow until handover, full simulated refund if charged. Cancel and rebook for changes. Receipt processed at or after expiry is reversed even if payment started earlier.|
|Q5 / 5|Provider, retry, receipt format and settlement reconciliation?|Simulator only, one attempt per booking. Definitive failure requires rebooking. Unknown outcome reconciles by same key. JSON invoice displayed with printable view. Real provider, tax invoice and refund policy require separate review.|
|Q6 / 5|What notification channels and guarantees?|Persist an in-app inbox. Email, SMS, preferences and external delivery guarantees require scope and provider decisions.|
|Q7 / 6|Handover evidence, late returns, no-shows and damage?|Staff ID, actual timestamp and optional notes. Pickup on scheduled day only. Manual overdue and no-show resolution, no automatic fees. Define reassignment and customer remedies before live operation.|
|Q8 / 6|Which reports and feedback options?|Admin booking counts by status and pickup range. One private 1–5 rating with optional comment per returned rental. Approved for Phase 6.2 on December 18, 2026 (PDF pp. 2 and 33). Only the owner sees the feedback. No exports or public reviews.|
|Q9 / 7|What deployment, quality and compliance targets apply?|Local demonstration, synthetic data, current Chrome and Firefox, keyboard-accessible forms. Measure latency, error rate and lag. Agree traffic, p95 target, uptime, retention, jurisdiction, backup and recovery objectives before production.|
|Q10 / 2|Which dependency patches are approved?|Start with the [compatibility matrix](ARCHITECTURE.md), verify support and patch advisories, lock resolved versions after clean builds. Recheck Boot and Cloud together.|

## Review priorities

Phase 3.3 follows pp. 22–24 of the project brief. The owner selected the name eureka-server and Spring Cloud 2025.1.5. Keep Eureka on loopback in the classroom. Use service names with the existing RestClient and Spring Cloud LoadBalancer for profile communication. Registry URLs may be overridden for trusted local environments. Never advertise secrets or expose this unauthenticated registry on a shared network.

Phase 3.2 implements the profile requirement on pp. 18–19 using the owner's requested synchronous REST integration. Account creation commits first. A durable pending state and idempotent retry replace the proposed account event. Customer and admin profile routes check live AuthService permissions. The local deployment uses an encrypted persistent keystore, exported public certificate and a separate service credential on loopback. These choices leave the PDF's booking and payment Kafka requirements unchanged.

Q1 affects stored data, Q3–Q5 affect customer commitments and money, and Q7 affects physical availability. Record changes with date, rationale, affected contracts and regression cases.

Phase 2 uses the explicitly approved local-only unsecured testing exception pending AuthService. Default configuration denies CRUD. Registration normalization removes spaces and hyphens and converts ASCII letters to uppercase. Only DELETE retires a vehicle. The classroom service uses one local actor for replay keys. Replace it with the authenticated subject before multi-user use.
