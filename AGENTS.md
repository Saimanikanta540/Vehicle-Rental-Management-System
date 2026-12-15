# Repository instructions

Phase 1 covers analysis and planning only. Wait for explicit approval before generating projects, wrappers, migrations or application code. Never push automatically.

- Read docs/PROJECT_SOURCE.md, REQUIREMENTS.md and DECISIONS.md under docs before changing scope. Cite the PDF page for a source change. Record new assumptions separately and update affected contracts and tests together.
- After approval follow docs/IMPLEMENTATION_PLAN.md in order. Start with vehicle-service. Use Java 21 and an independent Maven Wrapper in every Spring Boot root including gateway and discovery. Run .\mvnw.cmd verify on Windows or ./mvnw verify on Unix from each affected root. Global Maven is unavailable. For the UI use npm ci, npm test and npm run build once scripts exist.
- Keep services independently buildable. No shared entities, cross-schema reads or foreign keys, browser calls to internal services, or credentials in source. Use migrations, DTO validation, method authorization and centralized errors.
- Preserve half-open dates, serialized allocation, server pricing, idempotent payments and replay-safe events. Include negative and concurrency tests for changes to these invariants.
- Report actual checks and blockers. Preserve unrelated local changes and the original PDF.
