# Vehicle Rental Management System

## React frontend

**Phase 6.3.5.3 is completed and closed with documented verification limitations.** Customer Booking Review validates server pricing and checks the created hold before opening the payment placeholder. See [manual acceptance, independent evidence and waived checks](docs/TESTING_STRATEGY.md#phase-6353-booking-review).

**Phase 6.3.5.2 is completed and closed.** The customer marketplace and vehicle details use read-only vehicle requests through Gateway. See [automated and owner-reported live evidence](docs/TESTING_STRATEGY.md#phase-6352-vehicle-marketplace). The temporary SVG remains pending licensed photography.

From the repository root with Node 24 and npm installed, run these PowerShell commands (use `npm.cmd` if PowerShell blocks npm.ps1).

```powershell
Set-Location vehicle-rental-ui
npm ci
npm run lint
npm test
npm run build
npm run dev
```

Open http://localhost:5173 and try Vehicles, Back, Forward, /register and an unknown URL. Signed-out requests for /vehicles, /admin and /staff should reach /login. Choose future pickup and return dates, optionally enter a vehicle type, then sign in or create a customer account. Sign in after registration to restore the search. On /vehicles submit filters with Find Vehicles, open View Details and check a date range. Continue to Booking requests a quote. Confirming creates a real temporary reservation. Payment remains a placeholder. React Router links preserve the unexpired session in the running tab. Refreshing, loading a pasted protected URL as a new document, or opening a new tab starts a fresh app with no in-memory JWT. Sign in again in those cases or when the session expires.

For the public screens and authentication, reuse MySQL 3306, Eureka 8761, Auth 8081, User 8083 and Gateway 8540. Check the existing local database, RSA, certificate and profile-key environment first. If a service is already running, leave it running. For a cold start, use Workbench for MySQL and run each command in a separate PowerShell terminal at the repository root in this order.

```powershell
Set-Location backend/eureka-server; .\mvnw.cmd spring-boot:run
Set-Location backend/auth-service; .\mvnw.cmd spring-boot:run
Set-Location backend/user-service; .\mvnw.cmd spring-boot:run
Set-Location backend/api-gateway; .\mvnw.cmd spring-boot:run
Set-Location vehicle-rental-ui; npm.cmd run dev
```

Wait for service discovery before submitting forms. For marketplace integration also start the [local Kafka broker](#local-kafka) and check the existing topics. Use separate PowerShell terminals at the repository root for VehicleService (8082) and BookingService (8084). In each terminal reuse DB_USERNAME, DB_PASSWORD, PROFILE_SERVICE_KEY and the existing public JWT certificate. See [booking setup](#booking-setup) for secure prompts. Keep the default secured profile. Skip running services.

```powershell
Set-Location backend/vehicle-service; .\mvnw.cmd spring-boot:run
Set-Location backend/booking-service; .\mvnw.cmd spring-boot:run
```

VehicleService serves undated reads. BookingService supplies conflict checks for paired dates. No PaymentService or NotificationService is needed for this checkpoint.

During development only, open http://localhost:5173/dev/showcase and use Preview to switch between components and layouts. Workspace Account and Sign Out here change local presentation only. Check both themes at 320, 390, 768, 1024, 1280 and 1440 px. Open mobile navigation and widen to desktop. The drawer should close and main should receive focus. Check the compact Account button, Tab, Escape, focus return and Skip to content. Reload to verify the saved theme. The selector resets to the showcase. Production builds show Page not found at this path.

In the showcase, check Typography and Colors. Try arrow keys, Home and End on tabs. Open each dialog, tab through its controls and press Escape to return focus. Check the Empty table panel, fields and alerts. Vite stops on a port conflict. Press Q and Enter to quit. Use `npm run test:watch` for interactive tests or `npm run preview` after building for a local production preview.

No backend or environment file is needed for these checks. [The example](vehicle-rental-ui/.env.example) shows the Axios default `VITE_API_BASE_URL=http://localhost:8540/api`. The client currently permits only the local Gateway on port 8540 under /api. All VITE-prefixed values are public to the browser. Never put credentials or tokens there.

**Phase 6.2 · Private feedback and admin booking summary complete**

The December 18 closure review confirmed **114/114 tests passed** with zero failures, errors or skips. The owner reported successful Postman and MySQL Workbench checks for booking 6 and the admin report.

Customers can submit one private rating for each returned rental. Admins can count bookings by current status for a scheduled pickup range. See [setup and Workbench queries](#phase-62-setup), [Postman requests](docs/API_CONTRACTS.md#phase-62-feedback-and-summary) and [verification evidence](docs/TESTING_STRATEGY.md#phase-62-checks).

**Phase 6.1 · Pickup and return complete**

The December 18 review confirmed **104/104 passed** across 15 Surefire XML reports, with zero failures, errors or skips. The project owner reported successful Postman and MySQL verification for booking 6, including pickup, return, authorization, idempotency, cancellation restrictions, persistence, notifications and Kafka outage recovery. See the [test evidence and remaining limitations](docs/TESTING_STRATEGY.md#phase-61-handover-checks).

BookingService records staff handovers. VehicleService consumes returns without changing operational status. NotificationService uses its existing return handler. See [setup and SQL](#handover-setup), [Postman](docs/API_CONTRACTS.md#phase-61-pickup-and-return) and [test results](docs/IMPLEMENTATION_PLAN.md#phase-61-pickup-and-return).

**Phase 5.3 · NotificationService complete and locally verified**

**All 91 regression tests passed** across five applications, including all 20 NotificationService tests. The [14 Surefire reports](docs/IMPLEMENTATION_PLAN.md#phase-53-implementation--2026-12-18) show zero failures, errors or skips. The owner verified historical event delivery, the customer inbox, read tracking, persistence, duplicate prevention and recovery through Eureka and the gateway.

The persistent in-app inbox runs on 8086. Use [Notification setup](#notification-setup), then [Postman](docs/API_CONTRACTS.md#phase-53-notifications). The service subscribes to retained booking and payment events. Checkout continues during inbox downtime.

**Phase 5.2 · PaymentService and Kafka integration implemented and locally verified**

The owner verified checkout, confirmation, invoice retrieval, idempotency, duplicate prevention, cancellation and automatic refund. A payment committed during a Kafka outage. Its pending event published automatically after restart and BookingService confirmed the booking.

Use **bookingId** for payment and invoice lookup. For booking 4 and payment 2, use `GET /api/payments/4` and `GET /api/payments/4/invoice`.

**All 70 tests passed** across [10 Surefire XML reports](docs/IMPLEMENTATION_PLAN.md#phase-52-implementation--2026-12-17), with zero failures, errors or skips. BookingService and PaymentService now map UTC database timestamps directly, preventing the previous 5½-hour shift on the local JVM. See [automated coverage and remaining live checks](docs/TESTING_STRATEGY.md#phase-52-payment-checks).

PaymentService runs on 8085. Use the [setup and checks](#payment-setup) and [Postman requests](docs/API_CONTRACTS.md#phase-52-payments). The [Phase 5.1 broker](#local-kafka) is locally verified. Pickup and return are covered in Phase 6.1.

### Phase 4 · BookingService complete and locally verified

The available Maven Surefire reports confirm all 44 tests passed with zero failures, errors or skips. The project owner verified Eureka registration, routing through port 8540, customer and admin permissions, vehicle availability, quotes, booking and cancellation, automatic expiry and MySQL records. See the [Phase 4 verification record](docs/IMPLEMENTATION_PLAN.md#phase-4-verification) for concurrency results and unverified fleet recovery scenarios.

Start the [eight local applications](#start-the-local-registry-and-services), then use the [Phase 4 Postman examples](docs/API_CONTRACTS.md#phase-4-booking). Reservations stay pending for up to 15 minutes unless paid, declined or cancelled.

### Phase 3.4 verification

The project owner reported 53/53 automated tests passing and all Postman checks performed locally passing. The available Surefire reports show 49 passes, four skips and no failures or errors. See the [verification record](docs/IMPLEMENTATION_PLAN.md#phase-34-verification) for the differences and unconfirmed scenarios.

Restart VehicleService after upgrading from Phase 3.3. Its old JVM denied authenticated vehicle reads until restarted. Use the default secured profile. Fleet role changes take effect on token expiry or fresh login. See [security limitations](docs/SECURITY_DESIGN.md#phase-34-gateway-and-fleet-security).

Use [Postman through the gateway](docs/API_CONTRACTS.md#phase-34-gateway) after starting the six applications below. Jenkins remains on port 8080.

In Phase 3.3 all 40 automated tests passed with zero failures, errors or skips. The project owner started all four applications, confirmed all three Eureka registrations, checked the registry APIs in Postman and verified inter-service calls, customer registration, login, profile retrieval, pending profile recovery and MySQL records. See the [Phase 3.3 verification results](docs/IMPLEMENTATION_PLAN.md#phase-33-verification).

AuthService, UserService and VehicleService register with Eureka. AuthService and UserService resolve each other by service name with Spring Cloud LoadBalancer. The [Phase 3.2 verification](docs/IMPLEMENTATION_PLAN.md#phase-32-verification) covers the earlier direct connections.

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

## Local Kafka

On the development machine, the project owner moved Docker Desktop’s disk image from the C: drive to the D: drive through Docker Desktop settings. Kafka retained all four topics and the smoke message. This local storage choice requires no repository changes or drive setup on other machines. See the [post-migration checks](docs/IMPLEMENTATION_PLAN.md#phase-51-verification--2026-12-17).

For Windows development only. Run these PowerShell commands from the repository root with Docker Desktop using Linux containers. Compose runs Kafka alone. MySQL and the Java services continue running directly on Windows. The combined KRaft controller and JVM broker use the named volume `vehicle-rental_kafka-data`. Only `127.0.0.1:9092` is published. Windows applications connect to `localhost:9092`. This single replica has no failover, TLS or client authentication. Use only synthetic data.

```powershell
docker desktop start
docker compose config -q
docker compose up -d kafka
docker compose ps
docker compose logs --tail 15 kafka
Test-NetConnection 127.0.0.1 -Port 9092 -InformationLevel Quiet
docker compose exec -T kafka /opt/kafka/bin/kafka-cluster.sh api-versions --bootstrap-server localhost:9092
docker compose exec -T kafka /opt/kafka/bin/kafka-metadata-quorum.sh --bootstrap-server localhost:9092 describe --status
```

Skip the first command if Docker is already running. Wait for `Kafka Server started` before using the CLI. Confirm broker 1 advertises localhost:9092 and the quorum has one voter. On a fresh volume, create the following topics explicitly. These commands are safe to repeat and preserve existing topics. Check the description because --if-not-exists does not correct a mismatched topic.

```powershell
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic booking-events --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic payment-events --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic refund-requests --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic dev-smoke-test --partitions 1 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic payment-events.DLT --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic refund-requests.DLT --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic test-phase52-events --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic booking-events.DLT --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic booking-events.notification.DLT --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic payment-events.notification.DLT --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic test-phase53-events --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --create --if-not-exists --topic test-phase53-events.notification.DLT --partitions 3 --replication-factor 1
docker compose exec -T kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe --exclude-internal
```

Use only dev-smoke-test for a round trip. Record its next offset before publishing so later checks read the new message even on a reused volume. Use one smoke producer at a time.

```powershell
$offset = (docker compose exec -T kafka /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic dev-smoke-test --time latest).Split(':')[-1]
$message = "vrms-smoke-$([guid]::NewGuid())"
$message
$message | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic dev-smoke-test --sync
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic dev-smoke-test --partition 0 --offset $offset --max-messages 1 --timeout-ms 15000
docker compose restart -t 30 kafka
docker compose exec -T kafka /opt/kafka/bin/kafka-metadata-quorum.sh --bootstrap-server localhost:9092 describe --status
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic dev-smoke-test --partition 0 --offset $offset --max-messages 1 --timeout-ms 15000
docker volume inspect vehicle-rental_kafka-data
docker stats --no-stream vehicle-rental-kafka-1
```

Both reads should print the same message. After restart the leader epoch may increase. Check [topic contracts](docs/KAFKA_EVENTS.md) for payloads and keys. No application consumes the smoke topic.

Stop the local broker without removing data. Use the second command only when ready to start it again. Avoid volume deletion or pruning.

```powershell
docker compose stop -t 30 kafka
docker compose up -d kafka
```

## Phase 6.2 setup

Keep MySQL, Kafka, Eureka and the existing peer services running. Stop old gateway and BookingService processes from their own terminals before rebuilding, including any duplicate gateway launchers. A running JVM can lock the executable JAR on Windows. Use the existing JWT certificate and shared service key. Run these PowerShell commands sequentially from the repository root. Only use test schemas for the test variables.

```powershell
$env:DB_USERNAME = Read-Host 'MySQL username'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:PROFILE_SERVICE_KEY = [System.Net.NetworkCredential]::new('', (Read-Host 'Existing shared service key' -AsSecureString)).Password
$env:BOOKING_TEST_DB = 'booking_db_test'
$env:VEHICLE_TEST_DB = 'vehicle_db_test'
$env:PAYMENT_TEST_DB = 'payment_db_test'
$env:NOTIFICATION_TEST_DB = 'notification_db_test'

Set-Location backend/booking-service
.\mvnw.cmd "-Dtest.kafka=true" clean verify
Set-Location ../api-gateway
.\mvnw.cmd clean verify
Set-Location ../vehicle-service
.\mvnw.cmd verify
Set-Location ../payment-service
.\mvnw.cmd "-Dtest.kafka=true" verify
Set-Location ../notification-service
.\mvnw.cmd "-Dtest.kafka=true" verify
Set-Location ../..
```

Check each build before continuing. The full target is 114 tests with zero skips. Start BookingService in that terminal after successful verification. Flyway applies V4 on startup to booking_db and on integration testing to booking_db_test. No manual DDL is needed.

```powershell
java -Xms32m -Xmx256m -XX:+UseSerialGC -jar backend/booking-service/target/booking-service-0.0.1-SNAPSHOT.jar
```

Start the gateway in another terminal at the repository root after BookingService registers with Eureka. Use the existing secured configuration.

```powershell
java -Xms32m -Xmx256m -XX:+UseSerialGC -jar backend/api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar
```

Booking 6 already has feedback from the owner's verification. Preserve that record. For a fresh [Postman walkthrough](docs/API_CONTRACTS.md#phase-62-feedback-and-summary), substitute another booking ID in Workbench and Postman. Confirm ownership, RETURNED and no existing rating before submitting. Repeat the query after submission. Keep comments private.

```sql
USE booking_db;
SELECT version, success FROM flyway_schema_history WHERE version='4';
SELECT b.booking_id, b.customer_id, b.booking_status, f.rating, f.created_at
FROM bookings b LEFT JOIN feedback f ON f.booking_id=b.booking_id
WHERE b.booking_id=6;

SELECT CASE WHEN booking_status='PENDING_PAYMENT' AND expires_at <= UTC_TIMESTAMP(6)
            THEN 'EXPIRED' ELSE booking_status END AS current_status, COUNT(*) AS bookings_count
FROM bookings
WHERE pickup_date >= '2026-12-01' AND pickup_date < '2027-01-01'
GROUP BY current_status;
```

The report adds zeros for missing groups. Compare the sum to total while the booking state is stable.

## Handover setup

Use the existing MySQL schemas, credentials, PROFILE_SERVICE_KEY, public certificate, Eureka and Kafka broker. No new credentials or schemas. With Docker running, use the [local Kafka commands](#local-kafka) to ensure booking-events.DLT exists. The existing booking-events topic carries the return. Use test-phase53-events and its test dead-letter topic for broker tests only.

Stop older gateway, vehicle and booking JVMs before replacing them. Keep the secured default profile. In separate PowerShell terminals with the [existing credentials](#booking-setup), start from the repository root. Run builds sequentially. Let Flyway apply Vehicle V2 and Booking V3. Do not alter existing migrations. The packaged JAR commands avoid keeping Maven launchers in memory.

```powershell
Set-Location backend/vehicle-service
$env:VEHICLE_TEST_DB = 'vehicle_db_test'
.\mvnw.cmd verify
java -Xms32m -Xmx256m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -jar target/vehicle-service-0.0.1-SNAPSHOT.jar
```

```powershell
Set-Location backend/booking-service
$env:BOOKING_TEST_DB = 'booking_db_test'
.\mvnw.cmd "-Dtest.kafka=true" verify
java -Xms32m -Xmx256m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -jar target/booking-service-0.0.1-SNAPSHOT.jar
```

```powershell
Set-Location backend/api-gateway
.\mvnw.cmd verify
java -Xms32m -Xmx256m -XX:+UseSerialGC -XX:ActiveProcessorCount=2 -jar target/api-gateway-0.0.1-SNAPSHOT.jar
```

Use the [normal startup order](#start-the-local-registry-and-services) for other applications. Payment and Notification production code is unchanged. For their regression suites use [payment setup](#payment-setup) and [notification setup](#notification-setup). Complete the [Postman walkthrough](docs/API_CONTRACTS.md#phase-61-pickup-and-return). Then run these read-only checks in Workbench. Replace 42 with the test booking ID.

```sql
SET @booking = 42;
USE booking_db;
SELECT booking_id, vehicle_id, booking_status, payment_id, version FROM bookings WHERE booking_id=@booking;
SELECT * FROM handovers WHERE booking_id=@booking;
SELECT event_id, partition_key, envelope, attempts, published_at FROM outbox
WHERE topic='booking-events' AND partition_key=CAST(@booking AS CHAR)
  AND envelope->>'$.eventType'='VehicleReturned';

USE vehicle_db;
SELECT r.vehicle_id, r.booking_id, r.returned_at, v.availability_status
FROM last_returns r JOIN vehicles v ON v.vehicle_id=r.vehicle_id WHERE r.booking_id=@booking;

USE notification_db;
SELECT notification_id, user_id, message, event_id, created_at FROM notifications
WHERE booking_id=@booking AND notification_type='VehicleReturned';
```

Expect one handover and one return event. After delivery compare the event ID to the notice and the actual UTC return time to last_returns. Only the latest return per vehicle remains in that projection.

## Notification setup

Use the existing MySQL Workbench connection on localhost:3306. Run once.

```sql
CREATE DATABASE IF NOT EXISTS notification_db CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS notification_db_test CHARACTER SET utf8mb4;
```

Check the existing [Kafka topics](#local-kafka), including both notification dead-letter topics. The broker test uses only test-phase53-events and its dead-letter topic. No offset resets or database backfills are required.

In a new PowerShell terminal from the repository root, reuse your existing credentials and public certificate. Skip prompts for variables already set. The service does not need a private key or PROFILE_SERVICE_KEY.

```powershell
Set-Location backend/notification-service
$env:DB_USERNAME = Read-Host 'MySQL username'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:NOTIFICATION_TEST_DB = 'notification_db_test'
.\mvnw.cmd "-Dtest.kafka=true" clean verify
.\mvnw.cmd spring-boot:run
```

Defaults are DB_HOST=localhost, DB_PORT=3306, KAFKA_BOOTSTRAP_SERVERS=localhost:9092, EUREKA_SERVER_URL=http://localhost:8761/eureka/ and JWT_CERTIFICATE=$HOME/.vehicle-rental/auth.cer. The test opt-in selects the isolated suite. Runtime uses notification_db. Start MySQL and Kafka first, follow the [application order](#start-the-local-registry-and-services) and restart the gateway for its new routes. Check [Postman requests](docs/API_CONTRACTS.md#phase-53-notifications).

Use Workbench to check delivery, timestamps and duplicate IDs. Substitute the authenticated owner's numeric ID for 5.

```sql
USE notification_db;
SELECT notification_id, user_id, booking_id, notification_type, message, event_id, created_at, read_at
FROM notifications WHERE user_id = 5 ORDER BY created_at DESC, notification_id DESC LIMIT 20;
SELECT COUNT(*) AS unread FROM notifications WHERE user_id = 5 AND read_at IS NULL;
SELECT event_id, COUNT(*) FROM notifications GROUP BY event_id HAVING COUNT(*) > 1;
```

For [downtime recovery](docs/TESTING_STRATEGY.md#phase-53-notification-checks), run these from the repository root after restarting NotificationService.

```powershell
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group notification-service-bookings-v1
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group notification-service-payments-v1
```

## Payment setup

Start MySQL on localhost:3306 and the [local Kafka broker](#local-kafka). Check the topic list including payment-events.DLT and refund-requests.DLT. Only the payment broker test needs test-phase52-events. Use MySQL Workbench once.

```sql
CREATE DATABASE IF NOT EXISTS payment_db CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS payment_db_test CHARACTER SET utf8mb4;
```

Complete [booking setup](#booking-setup) as well. In the PaymentService terminal use the same credential prompts below. DB_USERNAME, DB_PASSWORD and PROFILE_SERVICE_KEY are required. Keep the existing public certificate. Defaults are DB_HOST=localhost, DB_PORT=3306, KAFKA_BOOTSTRAP_SERVERS=localhost:9092 and EUREKA_SERVER_URL=http://localhost:8761/eureka/. Booking and Payment use Flyway on startup and Hibernate validation. Never run the tests against normal schemas.

Run each block in a separate PowerShell terminal from the repository root. The test switches select isolated suites. The application always runs on its normal schema.

```powershell
Set-Location backend/payment-service
$env:PAYMENT_TEST_DB = 'payment_db_test'
.\mvnw.cmd "-Dtest.kafka=true" clean verify
```

```powershell
Set-Location backend/booking-service
$env:BOOKING_TEST_DB = 'booking_db_test'
.\mvnw.cmd clean verify
```

For VehicleService set VEHICLE_TEST_DB to vehicle_db_test and run `.\mvnw.cmd clean verify` there. Run the same command in api-gateway. Check skipped counts. Stop older JVMs, then use the [startup order](#start-the-local-registry-and-services). Run [checkout and cancellation](docs/API_CONTRACTS.md#phase-52-payments) through 8540. Verify each topic from the repository root. The commands below read without modifying application group offsets. An idle console reader exits on timeout.

```powershell
docker compose exec -T kafka /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --time latest
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic payment-events --from-beginning --property print.key=true --timeout-ms 10000
docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --all-groups --describe
```

Repeat the reader with booking-events and refund-requests. Use Workbench to compare IDs, amounts, status and publication times. Run each schema's queries separately.

```sql
USE payment_db;
SELECT payment_id, booking_id, amount, currency, payment_status, provider_ref, failure_code, version FROM payments ORDER BY payment_id DESC LIMIT 10;
SELECT * FROM invoices ORDER BY invoice_id DESC LIMIT 10;
SELECT * FROM reversals ORDER BY updated_at DESC LIMIT 10;
SELECT actor, resource_id, result_status FROM request_keys ORDER BY created_at DESC LIMIT 10;
SELECT event_id, topic, partition_key, attempts, published_at FROM outbox ORDER BY sequence_no DESC LIMIT 20;
SELECT * FROM inbox ORDER BY processed_at DESC LIMIT 10;

USE booking_db;
SELECT booking_id, booking_status, payment_id, expires_at, version FROM bookings ORDER BY booking_id DESC LIMIT 10;
SELECT * FROM booking_payments ORDER BY payment_id DESC LIMIT 10;
SELECT event_id, topic, partition_key, attempts, published_at FROM outbox ORDER BY sequence_no DESC LIMIT 20;
SELECT * FROM inbox ORDER BY processed_at DESC LIMIT 10;
```

## Booking setup

Run once in MySQL Workbench on the existing localhost:3306 connection. Use an account with schema access.

```sql
CREATE DATABASE IF NOT EXISTS booking_db CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS booking_db_test CHARACTER SET utf8mb4;
```

In separate PowerShell terminals for **VehicleService, BookingService and PaymentService**, use the existing MySQL credentials and the same PROFILE_SERVICE_KEY as AuthService and UserService. Skip prompts for variables already set. Keep the existing public certificate at `$HOME/.vehicle-rental/auth.cer`. No new keys are needed.

```powershell
$env:DB_USERNAME = Read-Host 'MySQL username'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:PROFILE_SERVICE_KEY = [System.Net.NetworkCredential]::new('', (Read-Host 'Existing shared service key' -AsSecureString)).Password
```

From the repository root in the BookingService terminal run the following before startup. Flyway migrates the test schema and Hibernate validates it. The test suite retains synthetic rows. Omit the test variable for isolated HTTP tests only. The normal application uses booking_db.

```powershell
Set-Location backend/booking-service
$env:BOOKING_TEST_DB = 'booking_db_test'
.\mvnw.cmd clean verify
Set-Location ../..
```

BOOKING_HOLD_MINUTES defaults to 15. The expiry sweep runs every 30 seconds. Restart VehicleService and API Gateway after upgrading. Stop older JVMs first. Never run an unsecured local fleet writer against an integrated booking database.

## Start the local registry and services

Keep the existing MySQL server on localhost:3306, schemas, RSA files and service key from Phase 3.2. No database or credentials are needed by Eureka. Stop older service processes before restarting them with the updated dependencies. Use a separate PowerShell terminal at the repository root for each command below. Reuse the [Auth and User environment variables](#two-powershell-terminals) and [Vehicle environment variables](#build-and-launch) in the corresponding terminals.

| Order | Application | Command from repository root |
|---|---|---|
| 1 | Eureka 8761 | `Set-Location backend/eureka-server` then `.\mvnw.cmd spring-boot:run` |
| 2 | UserService 8083 | `Set-Location backend/user-service` then `.\mvnw.cmd spring-boot:run` |
| 3 | AuthService 8081 | `Set-Location backend/auth-service` then `.\mvnw.cmd spring-boot:run` |
| 4 | VehicleService 8082 | `Set-Location backend/vehicle-service` then `.\mvnw.cmd spring-boot:run` |
| 5 | BookingService 8084 | `Set-Location backend/booking-service` then `.\mvnw.cmd spring-boot:run` |
| 6 | PaymentService 8085 | `Set-Location backend/payment-service` then `.\mvnw.cmd spring-boot:run` |
| 7 | NotificationService 8086 | `Set-Location backend/notification-service` then `.\mvnw.cmd spring-boot:run` |
| 8 | API Gateway 8540 | `Set-Location backend/api-gateway` then `.\mvnw.cmd spring-boot:run` |

The gateway needs only the existing public certificate at `$HOME/.vehicle-rental/auth.cer`. VehicleService and BookingService also use this certificate by default. Override its path with `JWT_CERTIFICATE` if needed. Keep private keys and the keystore password in AuthService only. Run `.\mvnw.cmd clean verify` in `backend/api-gateway` to run isolated gateway tests. No database is required for the gateway.

Open the [Eureka dashboard](http://localhost:8761/) after step 1. Refresh after the clients start and look for USER-SERVICE, AUTH-SERVICE, VEHICLE-SERVICE, BOOKING-SERVICE, PAYMENT-SERVICE, NOTIFICATION-SERVICE and API-GATEWAY marked UP at their corresponding ports. The standalone registry does not list itself. Clients default to `http://localhost:8761/eureka/`. Set `EUREKA_SERVER_URL` before starting a client only if using another trusted local registry. Never place secrets in that URL or instance metadata. The dashboard and registry are unauthenticated and loopback-only.

Use Postman for [discovery and recovery checks](docs/API_CONTRACTS.md#phase-33-discovery-checks). Registration and client caches take time to converge. The dashboard may briefly retain a stopped instance. Use the default VehicleService profile for gateway requests. Stop the gateway before running isolated unsecured fleet tests to avoid stale discovery entries.

## Run AuthService locally

[AuthService](backend/auth-service) runs on 127.0.0.1:8081. [UserService](backend/user-service) runs on 127.0.0.1:8083. Both use Java 21, Spring Boot 4.1.2 and Spring Cloud 2025.1.5 with independent Maven wrappers. Start Eureka first for service-to-service calls. The following direct-service checks also work independently of the gateway.

In MySQL Workbench connect to the existing localhost:3306 server and execute once:

```sql
CREATE DATABASE IF NOT EXISTS auth_db CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS auth_db_test CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS user_db CHARACTER SET utf8mb4;
CREATE DATABASE IF NOT EXISTS user_db_test CHARACTER SET utf8mb4;
```

### One-time RSA setup

Use JDK 21 keytool in PowerShell. Keep the encrypted private keystore outside the repository in your Windows user folder. Use a unique password and keep it in a password manager. Do not regenerate an existing key on restart. Only the exported public certificate is needed by UserService.

```powershell
$keytool = 'C:\Program Files\Java\jdk-21\bin\keytool.exe'
New-Item -ItemType Directory -Force "$HOME\.vehicle-rental"
& $keytool -genkeypair -alias auth -keyalg RSA -keysize 3072 -storetype PKCS12 -keystore "$HOME\.vehicle-rental\auth.p12" -dname "CN=AuthService" -validity 3650
& $keytool -exportcert -alias auth -keystore "$HOME\.vehicle-rental\auth.p12" -file "$HOME\.vehicle-rental\auth.cer"
```

Adjust the JDK path if needed. The commands prompt for the keystore password. Optional JWT_KEYSTORE and JWT_CERTIFICATE environment variables override the default file paths. Keep the private file and its password accessible only to AuthService. Tokens issued by Phase 3.1 require a fresh login. New tokens remain valid across restarts for up to 15 minutes.

### Two PowerShell terminals

Open both terminals at the repository root. Run the following in **each** terminal. Use MySQL credentials with access to the corresponding service and test schemas. Supply the same random secret of at least 32 characters in both terminals for PROFILE_SERVICE_KEY. Generate it once in a password manager. It authenticates internal REST requests and is separate from the keystore password. Do not include it in Postman or source control.

```powershell
$env:DB_HOST = 'localhost'
$env:DB_PORT = '3306'
$env:DB_USERNAME = Read-Host 'MySQL username'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL password' -AsSecureString)).Password
$env:PROFILE_SERVICE_KEY = [System.Net.NetworkCredential]::new('', (Read-Host 'Shared service key' -AsSecureString)).Password
```

**Terminal 1 · UserService**

```powershell
Set-Location backend/user-service
$env:USER_TEST_DB = 'user_db_test'
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

**Terminal 2 · AuthService**

```powershell
Set-Location backend/auth-service
$env:JWT_KEYSTORE_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Keystore password' -AsSecureString)).Password
$env:AUTH_TEST_DB = 'auth_db_test'
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

Each database suite requires its test switch above. Flyway migrates each schema and Hibernate validates it. No changes to the accounts table or signing keys are needed for discovery. Service names replace the previous direct URL settings.

Use the [Postman requests](docs/API_CONTRACTS.md#authservice-in-phase-31) to register and log in, then [read and edit the profile](docs/API_CONTRACTS.md#userservice-in-phase-32). Compare IDs using separate Workbench queries:

```sql
SELECT user_id, email, role, enabled, profile_status FROM auth_db.accounts;
SELECT user_id, name, phone, version FROM user_db.profiles;
```

## Run VehicleService locally

[VehicleService](backend/vehicle-service) provides versioned fleet CRUD, registration uniqueness, INR pricing, status changes, retirement and paged search. The default profile validates AuthService JWTs. Reserve the unsecured local profile for isolated fleet testing.

**Local testing only.** With the sole active profile `local` and address `127.0.0.1`, anyone on the machine can edit inventory. Never expose or proxy this profile. This profile disables Eureka. The default profile requires JWTs and enforces the [role matrix](docs/SECURITY_DESIGN.md#authorization-matrix).

### Database setup

Use JDK 21 and the existing MySQL 8.0.40 server at **localhost:3306** for every business service. Each owns its own schema on that server. Use only MySQL, including integration tests. Flyway migrates each schema and Hibernate validates it.

In MySQL Workbench, connect as `root` to `localhost:3306`. Open and execute [db/setup.sql](backend/vehicle-service/db/setup.sql) once. It creates missing schemas without dropping data. VehicleService uses `vehicle_db`. Tests use `vehicle_db_test` and retain synthetic rows.

### Build and launch

Use PowerShell from the repository root. Skip the password line if DB_PASSWORD is already set. Check for zero skipped tests. Use the last command only for manual CRUD testing. Press Ctrl+C to stop the service.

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

**Phase 2 manual verification complete.** The project owner tested all six vehicle operations in Postman against MySQL 8.0.40 on localhost:3306. Creation, listing, retrieval by ID, price update, maintenance status and retirement passed. MySQL confirmed the retained row was `RETIRED` at version `3`. Flyway V1 succeeded and Actuator reported `UP`.

**Phase 2 automated verification complete.** All nine VehicleService tests passed with zero failures, errors or skips. The suite covered two unit tests, six MySQL integration tests and one default security test. See the [verification record](docs/IMPLEMENTATION_PLAN.md).

[Repository](https://github.com/Saimanikanta540/Vehicle-Rental-Management-System) · [Contributor instructions](AGENTS.md) · [Original project brief](docs/Project.pdf)
