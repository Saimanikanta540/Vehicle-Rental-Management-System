# Vehicle Rental Management System

**Phase 3.1 complete · AuthService**

The project owner verified registration, login, JWT generation, BCrypt password hashing and negative scenarios using Postman and the existing MySQL server on localhost:3306. The final reported run passed all 12 automated tests with zero failures, errors or skips. See the [verification record](docs/IMPLEMENTATION_PLAN.md#phase-31-verification). Phase 3.2 remains on hold.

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

## Run AuthService locally

[AuthService](backend/auth-service) provides customer registration and login on 127.0.0.1:8081 using Java 21, Spring Boot 4.1.2, BCrypt and RS256 JWTs. It runs independently of VehicleService. There is no gateway or profile service yet.

In MySQL Workbench connect to the existing localhost:3306 server and execute once:

```sql
CREATE DATABASE IF NOT EXISTS auth_db CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS auth_db_test CHARACTER SET utf8mb4;
```

In PowerShell from the repository root, use an account with migration and data access to those two schemas. Skip the credential prompts if the variables are already set.

```powershell
Set-Location backend/auth-service
$env:DB_HOST = 'localhost'
$env:DB_PORT = '3306'
$env:DB_USERNAME = Read-Host 'MySQL username'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:AUTH_TEST_DB = 'auth_db_test'
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

Flyway creates the accounts table and Hibernate validates it. The two database tests require AUTH_TEST_DB set exactly to auth_db_test and roll back test writes. Startup uses auth_db. No local security override or JWT secret is required. AuthService generates an in-memory RSA key at startup. Tokens expire after 15 minutes or on restart, whichever comes first.

Use the [Postman requests](docs/API_CONTRACTS.md#authservice-in-phase-31) to register and log in. Inspect the saved account in Workbench without selecting its hash:

```sql
SELECT user_id, email, role, enabled, created_at FROM auth_db.accounts;
```

## Run VehicleService locally

[VehicleService](backend/vehicle-service) provides versioned fleet CRUD, registration uniqueness, INR pricing, status changes, retirement and paged search. Its security configuration is unchanged. AuthService tokens do not yet authorize fleet requests.

**Local testing only.** With the sole active profile `local` and address `127.0.0.1`, anyone on the machine can edit inventory. Never expose or proxy this profile. Other configurations deny vehicle access. JWT, role checks and service authentication are outstanding.

### Database setup

Use JDK 21 and the existing MySQL 8.0.40 server at **localhost:3306** for every business service. Each owns its own schema on that server. Use only MySQL, including integration tests. Flyway migrates each schema and Hibernate validates it.

In MySQL Workbench, connect as `root` to `localhost:3306`. Open and execute [db/setup.sql](backend/vehicle-service/db/setup.sql) once. It creates missing schemas without dropping data. VehicleService uses `vehicle_db`. Tests use `vehicle_db_test` and retain synthetic rows.

### Build and launch

Use PowerShell from the repository root. Skip the password line if DB_PASSWORD is already set. Run the last command after all nine tests pass with zero skipped. Press Ctrl+C to stop the service.

```powershell
Set-Location backend/vehicle-service
$env:DB_HOST = 'localhost'
$env:DB_PORT = '3306'
$env:DB_USERNAME = Read-Host 'MySQL username'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:VEHICLE_TEST_DB = 'vehicle_db_test'
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"
```

On Linux export the same variables, use `chmod +x mvnw` if needed and run `./mvnw clean verify`, then `./mvnw spring-boot:run -Dspring-boot.run.profiles=local`. Maven Wrapper downloads Maven 3.9.11 on first use. DB_HOST and DB_PORT default to 127.0.0.1 and 3306. DB_USERNAME and DB_PASSWORD are required for MySQL. Without VEHICLE_TEST_DB set exactly to vehicle_db_test, verification runs unit tests and **skips MySQL tests**. Clear credentials from the terminal environment after use.

### Exercise the local API

In Postman, send `GET http://127.0.0.1:8082/actuator/health` and check for `UP`. Import the [VehicleService collection](backend/vehicle-service/postman/VehicleService.postman_collection.json) and run it in order. It generates a unique registration and captures the created ID. See [API contracts](docs/API_CONTRACTS.md) for request and response details.

| Method and path | Behavior |
|---|---|
| POST /api/vehicles | Create with UUID Idempotency-Key, returns 201, Location and ETag |
| GET /api/vehicles | Filter by q, vehicleType, maxPrice, availabilityStatus, page and size |
| GET /api/vehicles/{id} | Read details with quoted version ETag |
| PUT /api/vehicles/{id} | Replace details including current numeric version |
| PUT /api/vehicles/{id}/status | Send availabilityStatus, version and UUID Idempotency-Key |
| DELETE /api/vehicles/{id} | Supply quoted ETag in If-Match, returns 204 and retains history |

Search matches name or normalized registration. The default is AVAILABLE, page 0 and size 20, maximum 100. Use MAINTENANCE or RETIRED explicitly to inspect those rows. Date parameters return 400 until BookingService integration. Conflicts return 409, stale If-Match returns 412. Retired registrations remain reserved.

### Verification results

**Manual verification complete.** The project owner tested all six vehicle operations in Postman against MySQL 8.0.40 on localhost:3306. Creation, listing, retrieval by ID, price update, maintenance status and retirement passed. MySQL confirmed the retained row was `RETIRED` at version `3`. Flyway V1 succeeded and Actuator reported `UP`.

**Automated verification complete.** All nine VehicleService tests passed with zero failures, errors or skips. The suite covered two unit tests, six MySQL integration tests and one default security test. See the [verification record](docs/IMPLEMENTATION_PLAN.md).

[Repository](https://github.com/Saimanikanta540/Vehicle-Rental-Management-System) · [Contributor instructions](AGENTS.md) · [Original project brief](docs/Project.pdf)
