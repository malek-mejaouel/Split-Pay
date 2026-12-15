# settlement-service (MS4)

| | |
|---|---|
| **Responsable** | Membre 4 |
| **Port** | 8084 |
| **Base de données** | MariaDB `settlement_db` (dédiée à ce service) |
| **Nom Eureka** | `SETTLEMENT-SERVICE` |

## Responsabilités
Dettes et leur remboursement ; orchestre la saga de paiement (idempotence).

## Interactions
- **Appel synchrone (OpenFeign)** : POST wallet-service `/api/wallets/transfers`
- **Événements publiés (RabbitMQ)** : `debt.created`, `debt.settled`, `settlement.failed`
- **Événements consommés (RabbitMQ)** : `expense.created`, `expense.cancelled`

## Création du projet (Spring Initializr)
Java 21 · Maven · Spring Boot 3.x · Spring Web, Spring Data JPA, PostgreSQL Driver, Validation, OpenFeign, Spring for RabbitMQ, Eureka Discovery Client, Config Client, Actuator, Resilience4j, OAuth2 Resource Server, springdoc-openapi, Lombok. 

## Règles à respecter
- Montants en `BigDecimal` (jamais `double`) ; `userId` toujours lu dans le JWT.
- Consommateurs d'événements **idempotents** (table / index sur `eventId`).

## Documentation détaillée
Contrat d'API, modèle de données et diagrammes : [`Documentation/Dossier_Technique.md`](../../Documentation/Dossier_Technique.md).

---

## Implementation

Debts between group members and their repayments. Spring Boot 3.5 / Java 17, port **8084**,
MariaDB `settlement_db`, RabbitMQ, Eureka, OpenFeign + Resilience4j. Built from the
"Settlement-Service — Design & Implementation Spec".

## Open and run in IntelliJ

1. **File → Open** → select this `settlement-service` folder (the one with `pom.xml`) → *Trust project*.
   IntelliJ imports it as a Maven project.
2. **File → Project Structure → Project SDK**: Java **17** (`temurin-17` is already installed).
3. **Settings → Build → Compiler → Annotation Processors**: tick *Enable annotation processing* (Lombok).
   Install the Lombok plugin if IntelliJ asks.
4. Pick a run configuration from the top toolbar (they are shared in `.run/`):

| Run configuration | Needs | Use when |
|---|---|---|
| **SettlementService (local H2)** | RabbitMQ only | MariaDB is not installed yet. Data goes to `./data/` (H2 in MariaDB mode). H2 console: http://localhost:8084/h2-console (JDBC URL from `application-local.yml`, user `sa`). |
| **SettlementService (local H2, plain)** | RabbitMQ only | Same, for IntelliJ Community (no Spring plugin). |
| **SettlementService (MariaDB)** | MariaDB + RabbitMQ (+ Eureka) | The real setup from the spec. |

Without IntelliJ: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`. Tests: `.\mvnw.cmd test`.

Config Server (8888) and Eureka (8761) are optional locally: the service starts and logs a warning
if they are down. The `local` profile disables Eureka; set `eureka.client.enabled: true` there once yours runs.

## Infrastructure

* **RabbitMQ**: already running on this machine (5672, UI http://localhost:15672, guest/guest).
* **MariaDB**: installed on this machine as the Windows service `MariaDB` (11.8, port 3306, starts automatically,
  root password `root`). `settlement_db` and the user `settlement`/`settlement` exist; Hibernate creates the tables.
  Shell: `& "C:\Program Files\MariaDB 11.8\bin\mariadb.exe" -u settlement -psettlement settlement_db`.
  On another machine: `docker compose up -d`, or install MariaDB and run [`db/schema.sql`](db/schema.sql) as root.
* **WireMock** (fake Wallet / Expense): `docker compose up -d wiremock` serves the stubs in `wiremock/mappings`
  on port 9090; then set `clients.wallet.url` / `clients.expense.url` to `http://localhost:9090`.

## Calling the API

**Swagger UI**: http://localhost:8084/swagger-ui.html (OpenAPI JSON at `/v3/api-docs`). Click an endpoint →
*Try it out* → fill `X-User-Id` (1 = creditor, 2 = debtor in the examples) → *Execute*.

Identity comes from the `X-User-Id` header (Phase 10 swaps it for the Keycloak JWT in `CurrentUserProvider`).
Open [`http/settlement.http`](http/settlement.http) in IntelliJ and click the green arrows: it walks through the
cash scenario, the error cases, balance, internal endpoint and a wallet repayment.

## Spec phases

| Phase | Status |
|---|---|
| 0 Environment | Done (project, `application.yml`, `docker-compose.yml`). |
| 1 Domain & DB | Done. CHECK constraints are declared with `@Check`, so Hibernate creates them on a fresh DB. |
| 2 Debt CRUD | Done. |
| 3 Repayments (cash) | Done, single `applyCompleted` method. |
| 4 Balance + internal endpoint | Done. |
| 5 Wallet over Feign | Done: ErrorDecoder, timeouts, circuit breaker, 4 outcomes (202 / 422 / 503 / timeout stays PENDING). |
| 6 Wallet events | Done, idempotent, invalid messages go to the DLQ. |
| 7 Expense integration | Done: Feign fetch, sum check, one transaction, duplicate-safe. |
| 8 Publishing events | Done, after commit (`@TransactionalEventListener`). |
| 9 Overdue job | Done (`settlement.overdue-cron`; every minute in the `local` profile). |
| 10 Team integration | Needs the team: Config Server repo, Gateway route, Keycloak, real Wallet/Expense. |
| 11 Evolutions | Done: `POST /groups/{groupId}/compensations`, `GET /groups/{groupId}/simplification`, `GET /groups/{groupId}/reliability`. |

Version note: start.spring.io no longer offers Boot 3.x, so the pom pins Boot **3.5.16** + Spring Cloud **2025.0.3**
(the spec requires 3.x). Resilience4j versions come from the Spring Cloud BOM.
