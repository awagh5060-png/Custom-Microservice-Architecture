# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Gatekeeper is an API gateway platform made of three Spring Boot 4.2.1 services (Java 21, Maven, Lombok). The structure follows the Coder Army course project (github.com/adityatandon15/Spring-Framework-Full-Course).

## Commands

There is no parent POM. Each service has its own Maven wrapper, so run commands from inside the service directory.

| Purpose | Windows PowerShell | Git Bash |
|---|---|---|
| Run | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` |
| All tests | `.\mvnw.cmd test` | `./mvnw test` |
| One test | `.\mvnw.cmd test "-Dtest=ClassName#method"` | `./mvnw test -Dtest='ClassName#method'` |
| Package | `.\mvnw.cmd package` | `./mvnw package` |

No linter or formatter is configured. Maven uses `JAVA_HOME` (JDK 21); the `java` on `PATH` is JDK 25.

## Services

| Directory | Role | Port | Infrastructure |
|---|---|---|---|
| `smart-gateway-service` | Data plane: routing, security, traffic management | 8080 | Redis, Kafka |
| `api-management-service` | Control plane: organizations, users, route configuration, audit | 8082 | PostgreSQL `gatekeeper_management`, Flyway, Kafka |
| `analyatic-service` | Analytics | 8081 | MongoDB, Kafka |

All three include Spring Security and the OAuth2 resource server starter. The gateway loads active routes from API management (`GET /api/gateway/routes`, as `gateway-service`) at startup, every 30 seconds, and on each Kafka event on `gateway-configuration-events`. `compose.yaml` starts Redis, Kafka and MongoDB.

The base package is `com.example.Gatekeeper.<service_name>`. The spellings `analyatic` (directory, package, class), `HeathResponse`, `responceDto` (package) and `managment` (migration file names) are in the code as written.

## Current state

- **Gateway:** `GET /health`, and every other path is proxied by `service/GatewayService`: route match, allowed methods, per-client rate limit (Redis), `Idempotency-Key` for POST (Redis), header rules, timeout. Each request on a matched route publishes one access event to Kafka from a background thread; events are dropped rather than delaying a request. Proxied routes are public; targets authenticate their own callers. Set `GATEKEEPER_GATEWAY_PASSWORD` to the `gateway-service` password, or no routes load. Rate limiting and idempotency answer 503 without Redis.
- **Analytics:** `event/AccessEventListener` reads access events from the Kafka topic `gateway-access-events` (`GATEKEEPER_ACCESS_TOPIC`) and stores them in MongoDB (`GATEKEEPER_MONGODB_URI`), one document per event ID. Invalid messages are skipped, and saving is retried until it succeeds. `GET /api/analytics/usage?from=&to=` returns totals per route (default: the last 24 hours) to a `TENANT_ADMIN`, for the organization in the token. `JWT_SECRET` must be set to the same value as in API management, or the service does not start. MongoDB must also be up at startup (index creation).

## API management

Layered as `controller` → `service` → `repository` → `entity`, with DTOs in `dto/requestDto` and `dto/responceDto`. `GET /health` (includes a database check), `POST /api/auth/login` and `/error` are public.

- **Tokens:** login returns an HS256 JWT (issuer `gatekeeper-api-management`, subject = username, claims `role` and `organizationId`). Send it as `Authorization: Bearer <token>`. `security/SecurityConfig` checks the signature, expiry and issuer, and maps `role` to `ROLE_<role>`. A token stays valid until it expires, even if the user is disabled in the meantime.
- The signing key comes from `JWT_SECRET` (at least 32 bytes). Without it a random key is generated at each start.
- **Organizations at login:** `TENANT_ADMIN` needs an `ACTIVE` organization. The seeded `platform-admin` and `gateway-service` accounts (`V3`) have none, and their tokens carry no `organizationId`.
- Login failures are thrown as `ResponseStatusException` (401 bad credentials, 403 inactive organization). Keep `/error` permitted, or every error status turns into an empty 403.
- Roles are rows seeded by `V2`: `PLATFORM_ADMIN`, `TENANT_ADMIN`, `GATEWAY_SERVICE`.

Platform admins manage organizations and their tenant admin under `/api/platform/organizations`. Tenant admins manage their own organization and routes under `/api/tenant/**`; the tenant always comes from the token (`service/TenantContext`). Every change writes an audit record, and route changes also write a configuration version. A route's `pathPattern` must start with `/<organization slug>/`. An organization has at most one user (`organization_id` is unique in `management_users`).

- Hibernate is set to `ddl-auto=validate`: Flyway owns the schema, and entities must match it.
- Migrations are PostgreSQL SQL, named `V<version>__<description>.sql` (two underscores; other names are silently skipped). Do not edit an existing migration, which fails Flyway's checksum validation once applied; add the next one (`V4__`).

## Tests and secrets

- Analytics tests use the local MongoDB (database `gatekeeper_analytics_test`, or `GATEKEEPER_MONGODB_TEST_URI`) and embedded Kafka; gateway tests mock Redis and API management. In `api-management-service`, the `@SpringBootTest` tests connect to the local PostgreSQL database and run Flyway against it.
- The PostgreSQL password comes from the `DB_PASSWORD` environment variable. `api-management-service` needs it to run and to run its `@SpringBootTest` tests. `V3` reads the seeded accounts' BCrypt hashes from `PLATFORM_ADMIN_PASSWORD_HASH` and `GATEWAY_SERVICE_PASSWORD_HASH`; set them before the first migration of a new database, or those accounts cannot log in.

## Spring Boot 4

Starters are split by technology (`spring-boot-starter-webmvc`, `spring-boot-starter-flyway`), each with a matching `-test` starter. Add dependencies in that form, not the Spring Boot 3 names.
