# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Gatekeeper is an API gateway platform made of three Spring Boot 4.2.1 services (Java 21, Maven, Lombok). It is at the scaffold stage.

The git root is the parent directory (`D:\FullStack`), which also holds the unrelated `taskflow/` project. Limit git commands to this directory (for example `git status -- .`).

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

All three include Spring Security and the OAuth2 resource server starter. No Kafka producers or consumers exist yet, and nothing connects the services.

The base package is `com.example.Gatekeeper.<service_name>`. The spellings `analyatic` (directory, package, class), `HeathResponse`, `responceDto` (package) and `managment` (migration file names) are in the code as written.

## Current state

- **Gateway:** the only endpoint is `GET /health`, built from the `info.app.*` properties. `SecurityConfig` permits it and requires authentication for everything else, with no authentication mechanism configured, so other requests are rejected.
- **Analytics:** only the application class; no `SecurityConfig`, so Spring Security defaults apply.

## API management

Layered as `controller` → `service` → `repository` → `entity`, with DTOs in `dto/requestDto` and `dto/responceDto`. `GET /health` (includes a database check), `POST /api/auth/login` and `/error` are public.

- **Tokens are issued but not accepted.** Login returns an HS256 JWT (issuer `gatekeeper-api-management`, subject = username, claims `role` and `organizationId`). There is no `JwtDecoder` and no `oauth2ResourceServer` setup, so no other endpoint can be reached with that token.
- The signing key comes from `JWT_SECRET` (at least 32 bytes). Without it a random key is generated at each start.
- **Organizations at login:** `TENANT_ADMIN` needs an `ACTIVE` organization. The seeded `platform-admin` and `gateway-service` accounts (`V3`) have none, and their tokens carry no `organizationId`.
- Login failures are thrown as `ResponseStatusException` (401 bad credentials, 403 inactive organization). Keep `/error` permitted, or every error status turns into an empty 403.
- Roles are rows seeded by `V2`: `PLATFORM_ADMIN`, `TENANT_ADMIN`, `GATEWAY_SERVICE`.

Only organizations, roles and users are mapped to entities. The rest of the schema (`db/migration/V1`) describes the intended domain: each organization owns routes, identified by `(organization_id, route_id)`, with allowed methods, header rules, rate limit, timeout, idempotency flag, versioned configuration snapshots and audit records. `organization_id` is unique in `management_users`, so an organization has at most one user.

- Hibernate is set to `ddl-auto=validate`: Flyway owns the schema, and entities must match it.
- Migrations are PostgreSQL SQL, named `V<version>__<description>.sql` (two underscores; other names are silently skipped). Do not edit an existing migration, which fails Flyway's checksum validation once applied; add the next one (`V4__`).

## Tests and secrets

- The gateway and analytics have only a `contextLoads` test. In `api-management-service`, the `@SpringBootTest` tests connect to the local PostgreSQL database and run Flyway against it.
- The PostgreSQL password comes from the `DB_PASSWORD` environment variable. `api-management-service` needs it to run and to run its `@SpringBootTest` tests. `V3` reads the seeded accounts' BCrypt hashes from `PLATFORM_ADMIN_PASSWORD_HASH` and `GATEWAY_SERVICE_PASSWORD_HASH`; set them before the first migration of a new database, or those accounts cannot log in.

## Spring Boot 4

Starters are split by technology (`spring-boot-starter-webmvc`, `spring-boot-starter-flyway`), each with a matching `-test` starter. Add dependencies in that form, not the Spring Boot 3 names.
