# Project source and traceability

Primary source is [Project.pdf](Project.pdf), Vehicle Rental Management System, 36 physical pages, 2,536,222 bytes. SHA-256 is `1C816DB2A8D7851EE658CDB4D9A97D6A718A64323484B06B7A0A63F93BCDCCE3`. Local pdfplumber extraction returned text on every page and zero embedded raster images. Read in physical page order, rejoining split table cells and names. This index summarizes the source without reproducing teaching code.

| Pages | Evidence | Planning destination |
|---|---|---|
|1–3|Ten-step customer journey, three human roles, backend payment actor, six functional modules including handover|F1–F9|
|4–6|Dashboard, gateway, discovery, messaging, persistence, service list and toolchain|ARCHITECTURE|
|7–9|Logical users, vehicles, bookings, payments and notifications, explicit ownership clarification|DATABASE_DESIGN|
|10–11|Six booking rules, Creta example, strict overlap predicates, concurrency, Vehicle first|F4–F6, TESTING_STRATEGY|
|12–14|Initializr settings, dependencies, packages, example properties and identity key|ARCHITECTURE, DATABASE_DESIGN|
|15–16|Entity fields, repository, business and HTTP layers, production additions|N2, API_CONTRACTS|
|17–18|Postman CRUD sample, incremental service sequence, credentials, profiles and search|IMPLEMENTATION_PLAN|
|19–20|Remaining services, 15 endpoint pairs and login flow|API_CONTRACTS|
|21–22|Bearer, roles, filter, admin example and discovery project|SECURITY_DESIGN|
|23–24|Registry settings, client registration and load-balanced routes|ARCHITECTURE|
|25–26|Booking event example, four event mappings, DTOs, retry, duplicates, optional outbox|KAFKA_EVENTS|
|27–28|Vite project, components, pages, Axios and six required screens|ARCHITECTURE|
|29–31|Gateway base URL, list rendering, routes, interceptor and storage caveat|ARCHITECTURE, SECURITY_DESIGN|
|32–33|Integrated demonstration, limited hold, settlement, confirmation, staff, feedback and compensation|F4–F9, ARCHITECTURE|
|34|Tools and twelve demonstration cases|TESTING_STRATEGY|
|35–36|Local deployment alternatives and fifteen submission items|IMPLEMENTATION_PLAN|

## Interpretation

The user selects React over the Angular alternative, Java 21, Spring Cloud Gateway and a wrapper per application. The PDF is a teaching guide. Sample snippets are illustrative where later requirements refine them. Preserve the recommended HTTP surface. Treat additional endpoints, schemas, operational policies and dependency pins as proposals. See [decisions](DECISIONS.md) for conflicts and pending approvals. No external repository state was used as a substitute for the PDF.
