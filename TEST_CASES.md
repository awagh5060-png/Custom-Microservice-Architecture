# Test cases: frontend and full run

None of these have been run yet. Mark each one when you check it.

## Setup

1. Create the database once: `createdb -U postgres gatekeeper_management`.
2. Set the variables in the PowerShell window you will run from:

   ```powershell
   $env:DB_PASSWORD = '<postgres password>'
   $env:JWT_SECRET = '<any text of 32 characters or more>'
   $env:GATEKEEPER_GATEWAY_PASSWORD = '<password for gateway-service>'
   ```

3. **New database only.** Before the first start, also set the BCrypt hashes of the two seeded accounts. PostgreSQL can make them:

   ```sql
   CREATE EXTENSION IF NOT EXISTS pgcrypto;
   SELECT crypt('<password>', gen_salt('bf', 10));
   ```

   ```powershell
   $env:PLATFORM_ADMIN_PASSWORD_HASH = '<hash of the platform-admin password>'
   $env:GATEWAY_SERVICE_PASSWORD_HASH = '<hash of the gateway-service password>'
   ```

   On a database that was already migrated these variables are ignored, and the old passwords still apply.

4. Start everything: `.\run-local.ps1`, then open <http://localhost:5173>.

## Login

| ID | Steps | Expected | Result |
|---|---|---|---|
| L1 | Sign in as `platform-admin` | Organizations screen | |
| L2 | Sign in with a wrong password | "Invalid credentials", still on login | |
| L3 | Sign in as `gateway-service` | Message that service accounts cannot use the console | |
| L4 | Sign in as a tenant admin | Routes screen with Routes, Usage, History, Organization | |
| L5 | Sign in as the tenant admin of a suspended organization | "Organization is not active" | |
| L6 | Reload the page while signed in | Still signed in | |
| L7 | Sign out, then reload | Login screen | |
| L8 | Restart API management without changing `JWT_SECRET`, then click a tab | Still signed in | |
| L9 | Change `JWT_SECRET`, restart API management, then click a tab | Back to login with "Your session has ended" | |

## Organizations and tenant admins (platform admin)

| ID | Steps | Expected | Result |
|---|---|---|---|
| P1 | Add organization `Acme`, slug `acme` | Listed as pending | |
| P2 | Add another with the same name or slug | Conflict message, form stays open | |
| P3 | Activate, then suspend, then reactivate | Status changes each time | |
| P4 | Create a tenant admin for Acme (password of 8+ characters) | "Tenant admin saved", username shown | |
| P5 | Open an organization with no tenant admin | Empty form with "Create tenant admin" | |
| P6 | Change the tenant admin's password and sign in with it | Sign-in works; old password fails | |
| P7 | Delete the tenant admin account | Empty create form again | |
| P8 | Edit the slug of an organization that has routes | "The slug cannot change while the organization has routes" | |
| P9 | Delete an organization and confirm | Gone from the list; its routes answer 404 through the gateway | |

## Routes and history (tenant admin)

Create route `demo`: path `/acme/demo/**`, target `http://localhost:9000`, prefix `/`, methods GET and POST, open.

| ID | Steps | Expected | Result |
|---|---|---|---|
| R1 | Save the route above | Listed as open, version 1 | |
| R2 | `curl.exe http://localhost:8080/acme/demo/hello` | 200, the sample target echoes path `/hello` | |
| R3 | Use a path outside `/acme/` | Error naming the required prefix | |
| R4 | Add a second route with route ID `demo` | "Route ID already exists" | |
| R5 | Close the route and call it | 404 within a few seconds | |
| R6 | Open it again and call it | 200 | |
| R7 | Edit the route | Route ID cannot be edited; version goes up | |
| R8 | Add a response header rule `X-Demo: yes` | `curl.exe -i` shows the header | |
| R9 | Set 3 requests a minute, call 4 times | Fourth call is 429 with `Retry-After` | |
| R10 | Turn on Idempotency-Key, POST twice with the same key | Second answer has `Idempotent-Replayed: true` | |
| R11 | Set timeout 1000 and call `/acme/demo/slow?ms=3000` | 504 | |
| R12 | Open "Versions" | One entry per change, newest first | |
| R13 | Delete the route and confirm | Gone from the list; calls answer 404 | |
| R14 | Open History | Create, update, open, close and delete entries with your username | |
| R15 | Rename the organization on the Organization tab | New name saved; path prefix unchanged | |

## Usage charts

| ID | Steps | Expected | Result |
|---|---|---|---|
| U1 | New organization, open Usage | "No requests in this time range" | |
| U2 | Send 10 calls to `/acme/demo/ok` and 3 to `/acme/demo/status/500`, then Refresh | Total 13, errors 3, bar shows both parts | |
| U3 | Switch between the time ranges | Numbers match the range | |
| U4 | Delete a route that had traffic | Its row shows the route ID and "(deleted)" | |
| U5 | Sign in as another organization's tenant admin | None of Acme's numbers appear | |
| U6 | Stop analytics and press Refresh | Error message; still signed in | |
| U7 | Start analytics with a different `JWT_SECRET` | Message about the secret; still signed in | |

## Full run: one request from client to chart

| ID | Steps | Expected | Result |
|---|---|---|---|
| F1 | `.\run-local.ps1` from a clean start, with no Docker | All windows start without errors | |
| F2 | Create a route in the console, wait a few seconds, call it with `curl.exe -i` | 200 with an `X-Correlation-ID` header | |
| F3 | Check the sample target window | The request is logged there | |
| F4 | Refresh Usage | The request is counted on that route | |
| F5 | Check History | The route creation is recorded | |
| F6 | Stop Kafka, call the route | Still 200; that event may be missing from Usage | |
| F7 | Stop Redis, call a route with a rate limit | 503 | |

## Layout

| ID | Steps | Expected | Result |
|---|---|---|---|
| V1 | Narrow the window to phone width | Login and route lanes stack; tables scroll sideways | |
| V2 | Use only the keyboard to add a route | Focus is always visible | |
