# Incremental delivery plan

Each row is a gate. Complete service-level tests before integrating dependent functionality. Subsequent phases require approval to leave Phase 1.

| Phase | Work | Exit evidence |
|---|---|---|
|1 Analysis and architecture|Review source, requirements, boundaries, schemas, contracts, threats, risks and tests.|Twelve requested Markdown files, page traceability and outstanding policy choices available. Owner approval pending.|
|2 Vehicle foundation|Resolve Q1/Q10. Generate only vehicle-service first via Initializr with wrapper, Java 21, JAR, MySQL migrations, Actuator, JWT test identities and layered CRUD.|Clean wrapper verify without installed Maven. Workbench confirms schema isolation. Postman creates, reads, updates and retires the Creta. Invalid data, duplicate registration and forbidden writes fail. Keep incomplete integrations local.|
|3 Identity and routing|Resolve Q2. Build Auth then User with separate wrappers. Introduce Kafka and profile outbox. Add discovery-server then api-gateway and replace test identities with real JWTs.|Registration survives delayed profile creation. Login, role checks, profile ownership and disabled accounts tested. Running services discoverable, UI-facing routes resolve by name. Private routes denied.|
|4 Booking and search|Resolve Q3/Q4. Build Booking, integrate fleet gate and availability, quote, create, history, cancellation and expiry. Test with fixture events.|Adjacent dates succeed. Race admits one conflicting request. Rate changes require consent. Expiry releases capacity and replay never reopens a terminal booking.|
|5 Payments and notifications|Resolve Q5/Q6. Build Payment then Notification. Integrate simulator, invoice, outbox, consumers, retries, reconciliation and refunds.|Success confirms exactly once. Failed or expired holds release. Late charges reverse once. Broker restart recovers notices. Six business apps register and all gateway routes pass.|
|6 Operations and React|Resolve Q7/Q8. Add staff lifecycle, admin reports and feedback. Create UI with Vite, Router, Axios, auth context and role screens.|Browser completes customer, admin and staff journeys through gateway. Returned rental appears in history with feedback. Invoice and notices visible. UI tests and production build pass.|
|7 System verification and submission|Resolve Q9 for demo. Run full test matrix, fresh installation, failure drills and demonstration. Package evidence.|All twelve PDF cases pass with linked artifacts. Eight wrappers verify independently. No secrets in deliverables. Reproduce demo from clean checkout and review all fifteen submission items.|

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
|9|REST documentation|API_CONTRACTS and verified OpenAPI exports|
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
