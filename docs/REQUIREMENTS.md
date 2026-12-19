# Software requirements specification

The system covers account creation through rental return. Payment is a machine responsibility. Pickup and return are a business module inside Booking. The identifiers below link source obligations to the [verification plan](TESTING_STRATEGY.md). Details beyond the source are proposals in [decisions](DECISIONS.md).

## Functional scope

| ID | Actor and observable outcome | Pages |
|---|---|---|
|F1|Customer registers and logs in with email and password. Auth securely stores a BCrypt hash, verifies credentials, issues a signed identity and role JWT and rejects invalid access.|1–2,18,20–22,31–32|
|F2|Create, view and update customer profiles. Admin manages users and reports with full administrative access. Report content and user actions are unspecified.|2,18,21|
|F3|Admin adds, lists, reads, edits and deletes vehicles. Staff manages vehicle status. Customer searches available vehicles, sees names, types and daily prices and selects a vehicle.|1–2,14–19,28–30,32|
|F4|Customer chooses pickup and return. Require pickup before return, operational availability throughout and no overlapping reservation on that vehicle. Pending and confirmed intervals block. Adjacent rentals are allowed. Protect concurrent requests.|10–11,32|
|F5|Calculate calendar days times daily rate. Show charges before customer commits. Create a limited pending payment hold, return details and history, support cancellation and release inventory after cancellation, failure or timeout.|1,10–11,19–20,32–33|
|F6|Process simulated or sandbox payment, persist transaction method, amount, timestamp and status, expose payment lookup and generate invoice. Only successful payment can confirm a live booking. Compensate inconsistent outcomes.|3,9–10,19–20,33|
|F7|Generate asynchronous booking, successful payment and cancellation notices. Notify Vehicle and Notification on return. Customer receives confirmation after payment.|1,19,25–26,33|
|F8|Staff records pickup and return details. Customer returns vehicle, sees rental history and feedback options. Admin manages bookings.|1–3,19,28,33|
|F9|React customer and admin dashboards support the integrated journey, registration, login, search, details, dates, payment, invoice, profile and history through routed screens.|4,27–33|

## Submission review

**F2 remains open for review before final submission** (PDF pp. 2, 18, 21). Administrator user management is required. The PDF does not specify individual directory operations. Demonstrate known-ID profile lookup and name/phone editing alongside booking reports, then confirm whether these satisfy the assessment criteria. If broader management is mandatory, obtain scope approval and verify it before marking F2 complete. The account directory and role or enabled-state controls are deferred. F9 dashboard delivery and N5 integration evidence remain future work.

## Non-functional and delivery constraints

| ID | Requirement and verification | Pages |
|---|---|---|
|N1|Six independent Spring Boot services, private MySQL data, Eureka registration and one load-balanced gateway for React. Verify isolation and all six routes.|3–9,14,22–24|
|N2|Java 21 Maven JARs, layered responsibilities, DTOs, validation, proper statuses, centralized exceptions, Actuator and restricted CORS. Inspect builds and error responses.|5–6,12–16|
|N3|Spring Security, token filter, role enforcement including admin-only vehicle creation, protected requests and appropriate 401/403. Review storage and CSRF before production.|18,20–22,31,34|
|N4|Transactional overlap control and finite holds. Spring Kafka event DTOs, asynchronous processing, retries and duplicate handling. Verify under races and outages.|11,25–26,33|
|N5|Test each service before integrated testing. Supply API documentation, local demonstration and complete submission evidence.|17–18,34–36|

The PDF sets no latency, throughput, uptime, recovery, retention, accessibility or browser support targets. Proposed checks and unresolved scope are separated in DECISIONS.md. The wrapper requirement comes directly from the user.
