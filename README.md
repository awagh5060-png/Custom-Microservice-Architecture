# Gatekeeper

A multi-tenant API gateway built as three Spring Boot services (Java 21, Maven). It follows the GateKeeper project from the [Coder Army Spring course](https://github.com/adityatandon15/Spring-Framework-Full-Course).

| Service | Port | What it does | Needs |
|---|---|---|---|
| `api-management-service` | 8082 | Control plane: organizations, tenant admins, routes, version history, audit | PostgreSQL, Kafka |
| `smart-gateway-service` | 8080 | Data plane: proxies requests and applies each route's policies | Redis, Kafka, API management |
| `analyatic-service` | 8081 | Analytics. Only `GET /health` so far | MongoDB, Kafka |

## How it works

A platform admin creates an organization and its tenant admin. The tenant admin defines routes under `/<organization slug>/`. The gateway loads the active routes from API management at startup, every 30 seconds and on each configuration event from Kafka.

For each request the gateway matches a route, checks the method, applies the rate limit, checks the `Idempotency-Key` on POST requests, applies header rules and forwards with the route's timeout. Proxied routes are public at the gateway; the target service authenticates its own users.

## Setup

1. Install JDK 21 and PostgreSQL, and create a database named `gatekeeper_management`. The service connects as the `postgres` user.
2. Start Redis, Kafka and MongoDB. `compose.yaml` defines all three if you use Docker.
3. Set the environment variables **before the first start** of API management. The first database migration stores the two password hashes, and without them those accounts cannot log in.

| Variable | Used by | Value |
|---|---|---|
| `DB_PASSWORD` | API management | PostgreSQL password |
| `PLATFORM_ADMIN_PASSWORD_HASH` | API management | BCrypt hash for `platform-admin` |
| `GATEWAY_SERVICE_PASSWORD_HASH` | API management | BCrypt hash for `gateway-service` |
| `JWT_SECRET` | API management | At least 32 bytes. Without it, tokens stop working on restart |
| `GATEKEEPER_GATEWAY_PASSWORD` | Gateway | The plain `gateway-service` password. Without it, no routes load |

## Run

Start API management first, then the gateway, each in its own terminal:

```powershell
cd api-management-service
.\mvnw.cmd spring-boot:run
```

On Linux or macOS use `sh mvnw spring-boot:run`.

## Try it

All calls go to API management on port 8082. Every call after login needs `Authorization: Bearer <token>`.

1. `POST /api/auth/login` as `platform-admin`:
   ```json
   { "username": "platform-admin", "password": "<password>" }
   ```
2. `POST /api/platform/organizations`:
   ```json
   { "name": "FoodFast", "slug": "foodfast" }
   ```
3. `PATCH /api/platform/organizations/{id}/status`:
   ```json
   { "status": "ACTIVE" }
   ```
4. `POST /api/platform/organizations/{id}/tenant-admin`:
   ```json
   { "username": "foodfast-admin", "password": "<at least 8 characters>" }
   ```
5. Log in as `foodfast-admin`, then `POST /api/tenant/routes`:
   ```json
   {
     "routeId": "orders",
     "name": "Orders",
     "pathPattern": "/foodfast/orders/**",
     "targetBaseUrl": "http://localhost:8093",
     "targetPathPrefix": "/orders",
     "requestsPerMinute": 60,
     "responseTimeoutMs": 3000,
     "idempotencyEnabled": true,
     "active": true,
     "allowedMethods": ["GET", "POST"],
     "headerRules": []
   }
   ```

A request to `http://localhost:8080/foodfast/orders/1` now reaches `http://localhost:8093/orders/1`.

## Tests

Run `.\mvnw.cmd test` inside a service directory. API management's tests use the local PostgreSQL database.

## Not built yet

- Request events from the gateway, and analytics storage and reports
- A platform view of infrastructure health
- Audit records for failed actions
