# Repository instructions

Build a beginner-friendly university project that satisfies docs/Project.pdf and is easy to explain in demonstrations and interviews. Stay within the approved phase. Never push automatically.

## Keep development simple

- Follow KISS (Keep It Simple, Stupid) and YAGNI (You Aren't Gonna Need It). Use standard Spring Boot project structures and conventions.
- Prefer editing existing files for minor changes. Avoid unnecessary files, utilities, scripts, configurations and abstraction layers. Update existing documentation unless a new document is genuinely necessary.
- Add enterprise patterns, dependencies or infrastructure only when the original project or correctness requires them.
- Do not create custom PowerShell, Python or shell scripts for routine development or verification unless explicitly requested.
- Use standard Maven Wrapper commands for builds, running and testing, including clean verify, spring-boot:run and test.
- Manage databases in MySQL Workbench. Use only the existing MySQL server at localhost:3306 with separate schemas for each service and its tests. Retain Flyway migrations and Hibernate schema validation. Supply credentials via environment variables and keep them outside version-controlled files.
- For every current and future microservice, use Postman exclusively for manual REST API testing. Maintain the existing collections and keep REST documentation in docs/API_CONTRACTS.md. Do not add Swagger, Springdoc or OpenAPI dependencies, annotations or configuration. Use JUnit and Mockito for automated testing.

## Preserve project requirements

- Preserve all six business microservices, Kafka integration, Eureka, Spring Cloud Gateway, Spring Security with JWT and booking concurrency guarantees.
- Read docs/PROJECT_SOURCE.md, REQUIREMENTS.md and DECISIONS.md under docs before changing scope. Cite the PDF page for a source change. Record new assumptions separately and update affected contracts and tests together.
- Follow docs/IMPLEMENTATION_PLAN.md in order. Use Java 21 and an independent Maven Wrapper in every Spring Boot root including gateway and discovery. Run .\mvnw.cmd verify on Windows or ./mvnw verify on Unix from each affected root. Global Maven is unavailable. For the UI use npm ci, npm test and npm run build once scripts exist.
- Keep services independently buildable. No shared entities, cross-schema reads or foreign keys, browser calls to internal services, or credentials in source. Use migrations, DTO validation, method authorization and centralized errors.
- Preserve half-open dates, serialized allocation, server pricing, idempotent payments and replay-safe events. Include negative and concurrency tests for changes to these invariants.
- Report actual checks and blockers. Preserve unrelated local changes and the original PDF.
