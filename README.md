# Vehicle Rental Management System

**Phase 1 · Architecture proposal awaiting approval**

Customers find a vehicle, compare dates and rental charges, reserve it for a limited payment window and receive confirmation after successful payment. Staff record pickup and return. Administrators manage accounts, fleet, reservations and reports.

The planned system uses React, Java 21, Spring Boot, Spring Security with JWT, MySQL, Eureka, Spring Cloud Gateway and Apache Kafka. Six business services own separate schemas. Gateway and discovery run independently. The benchmark journey is a Hyundai Creta from 10 to 13 December at ₹2,500 per day for a total of ₹7,500.

## Review guide

| Question | Document |
|---|---|
|What did the 36 pages specify?|[Source index](docs/PROJECT_SOURCE.md) and [requirements](docs/REQUIREMENTS.md)|
|What needs approval?|[Decisions and open questions](docs/DECISIONS.md)|
|How do services, screens and dependencies fit together?|[Architecture and lifecycle](docs/ARCHITECTURE.md)|
|Who owns each record?|[Database design](docs/DATABASE_DESIGN.md)|
|How do components communicate?|[REST contracts](docs/API_CONTRACTS.md) and [Kafka events](docs/KAFKA_EVENTS.md)|
|Who can perform each action?|[Security design](docs/SECURITY_DESIGN.md)|
|How will delivery be verified?|[Implementation plan](docs/IMPLEMENTATION_PLAN.md) and [testing strategy](docs/TESTING_STRATEGY.md)|

## Development status

This checkout is at the planning stage. There are no runnable applications yet. After approval, start with Vehicle and generate a Maven Wrapper in each of the eight Spring Boot application roots. Use `.\mvnw.cmd verify` on Windows or `./mvnw verify` on Unix inside each app. No system Maven installation is required.

[Repository](https://github.com/Saimanikanta540/Vehicle-Rental-Management-System) · [Contributor instructions](AGENTS.md) · [Original project brief](docs/Project.pdf)
