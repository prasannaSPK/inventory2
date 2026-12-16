

<img width="1680" height="1050" alt="Screenshot 2026-12-15 at 11 03 20 PM" src="https://github.com/user-attachments/assets/fe51ef2a-0f58-42a0-8b7a-d8ab9382fb77" />


<img width="1680" height="1050" alt="Screenshot 2026-12-15 at 11 03 28 PM" src="https://github.com/user-attachments/assets/775e7b37-97d8-45c7-b311-65643cff0974" />






# Flagship Projects – Full-Stack Interview Portfolio

Two production-style applications in one monorepo, built to be demoed live in an interview.

| | **A. Order & Inventory Manager** | **B. Multi-Tenant Support Desk** |
|---|---|---|
| Frontend | React 18 + TypeScript (Vite) | Angular 19 + Angular Material |
| Backend | Spring Boot 3.3 / Java 21 | Spring Boot 3.3 / Java 21 |
| Data | PostgreSQL + Flyway (`orders` DB) | PostgreSQL + Flyway (`support` DB) |
| Shows | Transactions, concurrent stock updates, **idempotent checkout**, validation, JWT roles | **Tenant isolation**, RBAC with method security, search/filter/paging, **audit history**, negative security tests |
| Ports (compose) | UI `3001`, API `8081` | UI `3002`, API `8082` |

```
flagship-projects/
├── order-inventory/
│   ├── backend/     Spring Boot (com.flagship.orders)
│   └── frontend/    React + TS + Vite (incl. /race-demo page)
├── support-desk/
│   ├── backend/     Spring Boot (com.flagship.support)
│   └── frontend/    Angular + Material
├── infra/
│   ├── db/init.sql  creates the orders + support databases
│   └── terraform/   AWS skeleton: VPC, ALB, ECS Fargate, RDS, ECR (placeholders)
├── docker-compose.yml
├── .env.example
└── .github/workflows/ci.yml
```

---

## Architecture

```
                 ┌────────────────────── Browser ──────────────────────┐
                 │  React SPA (3001)                Angular SPA (3002) │
                 │  access token in memory, refresh token in an        │
                 │  HttpOnly SameSite=Strict cookie (path /api/auth)   │
                 └───────┬───────────────────────────────────┬─────────┘
                         │ REST + JSON, Bearer JWT (RS256)   │
               ┌─────────▼─────────┐               ┌─────────▼─────────┐
               │ order-backend     │               │ support-backend   │
               │ Spring Security   │               │ Spring Security   │
               │ (resource server) │               │ + tenant JWT conv.│
               │ Bean Validation   │               │ @PreAuthorize     │
               │ RFC 7807 errors   │               │ RFC 7807 errors   │
               └─────────┬─────────┘               └─────────┬─────────┘
                         │ JDBC / Flyway                      │
                     ┌───▼────────────── PostgreSQL ─────────▼───┐
                     │   db: orders                db: support    │
                     └────────────────────────────────────────────┘

AWS (infra/terraform): Route53/ACM → ALB (host-based rules) → 4 ECS Fargate services (private
subnets) → RDS PostgreSQL (private). Images in ECR; secrets in Secrets Manager.
```

**Shared conventions in both backends**
- Stateless JWT (RS256). Short-lived access token in the response body plus a refresh token in an HttpOnly cookie. Keys come from env vars (`JWT_PRIVATE_KEY` / `JWT_PUBLIC_KEY`). If both are empty, an ephemeral key pair is generated (local dev only).
- Errors are always `application/problem+json`, with a machine-readable `code` and, for validation failures, an `errors[]` array of `{field, message}`. 401 and 403 responses use the same shape.
- `application.yml` is fully env-driven: `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `CORS_ALLOWED_ORIGINS`, `COOKIE_SECURE`, and so on.
- OpenAPI: `/swagger-ui.html` and `/v3/api-docs`. Health: `/actuator/health/{liveness,readiness}`.
- Hibernate runs with `ddl-auto: validate`. Flyway owns the schema, and seed data is loaded in `V2__seed_data.sql`.

### A. How checkout stays correct under concurrency
1. `POST /api/orders/checkout` requires an `Idempotency-Key` header (8–100 chars).
2. If an order already exists for `(user_id, idempotency_key)`, the original order is replayed: **200** with header `Idempotent-Replayed: true`. If the same key is sent with a different cart, the response is **422 `IDEMPOTENCY_KEY_REUSED`**; a request hash is stored to detect this.
3. Otherwise, one transaction does the following:
   - For each cart line, sorted by product id to avoid deadlocks, it runs `UPDATE products SET stock = stock - :qty WHERE id = :id AND stock >= :qty`.
   - If 0 rows are updated, it throws, the transaction rolls back (including earlier lines), and the response is **409 `OUT_OF_STOCK`**.
   - It inserts the order and its items, then clears the cart → **201**.
4. `UNIQUE (user_id, idempotency_key)` on `orders` handles two retries with the same key arriving at the same moment. The loser catches `DataIntegrityViolationException` and replays the winner's order.
5. Admin product edits use JPA `@Version` optimistic locking (stale version → **409 `CONCURRENT_MODIFICATION`**). A `CHECK (stock >= 0)` constraint acts as the last line of defense.

### B. How tenant isolation is enforced
- The tenant (`org` claim) is read **only from the validated JWT**. Request bodies have no `orgId` field, and unknown fields are ignored.
- `TenantJwtAuthenticationConverter` re-checks every token against the DB: the user exists and is active, and the token's `org` matches the user's org. Authorities come from the DB role, not from the token. This means a forged or changed claim is rejected, and a demoted user loses rights immediately.
- Every repository query is scoped by `org_id`. A ticket in another org returns **404**, never 403, so ticket IDs cannot be enumerated (IDOR-safe). Customers only see their own tickets and never see internal comments.
- `@PreAuthorize` method security: CUSTOMER < AGENT < ADMIN. Only staff can change status, assignee or priority, and view the audit log. Only ADMIN can delete tickets or create users. An assignee must be staff **in the same org**.
- Every change writes an `audit_events` row (actor, action, field, old → new, timestamp), shown as a timeline on the ticket page.

---

## Running locally

### Option 1 – Docker Compose (everything)
```bash
cp .env.example .env            # set POSTGRES_PASSWORD; JWT keys may stay empty for local dev
docker compose up --build
```
- Order & Inventory UI → http://localhost:3001 · API docs → http://localhost:8081/swagger-ui.html
- Support Desk UI → http://localhost:3002 · API docs → http://localhost:8082/swagger-ui.html

Frontend images read `API_URL` **at container start**: `docker-entrypoint.d/40-app-config.sh` writes `config.js`. The same image therefore works in every environment.

### Option 2 – Without Docker (dev servers)
Requirements: Java 21, Maven 3.9+, Node 20+ (22 recommended), and PostgreSQL 14+ with databases `orders` and `support`.
```bash
# backends (each in its own terminal)
cd order-inventory/backend && DB_PASSWORD=<pw> mvn spring-boot:run      # :8081
cd support-desk/backend    && DB_PASSWORD=<pw> mvn spring-boot:run      # :8082

# frontends
cd order-inventory/frontend && npm install && npm run dev               # http://localhost:5173
cd support-desk/frontend    && npm install && npx ng serve              # http://localhost:4200
```
The API URL can be set via `public/config.js` (runtime) or, for React, via `VITE_API_URL` at build time.

### Demo accounts (password for all: `Password123!`, seeded by Flyway, local/demo only)
| App | Email | Role |
|---|---|---|
| A | `admin@shop.test` | ADMIN |
| A | `alice@shop.test`, `bob@shop.test` | CUSTOMER |
| B – Acme Corp | `admin@acme.test` / `agent@acme.test` / `agent2@acme.test` | ADMIN / AGENT / AGENT |
| B – Acme Corp | `customer@acme.test` / `customer2@acme.test` | CUSTOMER |
| B – Globex | `admin@globex.test` / `agent@globex.test` / `customer@globex.test` | ADMIN / AGENT / CUSTOMER |

---

## Tests

```bash
# Integration tests use Testcontainers (needs Docker) ...
cd order-inventory/backend && mvn test
cd support-desk/backend    && mvn test
# ... or an existing Postgres DB (it is flyway-cleaned + migrated by the tests!):
TEST_DB_URL=jdbc:postgresql://localhost:5432/orders_test  mvn test   # optional TEST_DB_USERNAME / TEST_DB_PASSWORD
```

| Suite | What it proves |
|---|---|
| `CheckoutConcurrencyIT` (A) | Two customers check out the last unit at the same time → **exactly one 201 and one 409**, stock ends at 0, one order row. A retry with the same key → same order id, `Idempotent-Replayed: true`, no duplicate and no extra decrement. Concurrent retries with the same key; key reuse with a different cart → 422; rollback of multi-line carts. |
| `ApiSecurityAndValidationIT` (A) | 401 without/with an invalid token, 403 when a customer calls admin APIs, 400 validation with field errors, missing Idempotency-Key, optimistic-lock 409, customers can't read others' orders. |
| `OrderServiceTest`, `RequestHasherTest` (A) | Unit tests (Mockito): replay logic, cart hash stability. |
| `TenantIsolationIT` (B) | Cross-tenant read/update/comment/audit → 404, list never leaks other orgs, `orgId` in the body is ignored, cross-org assignee rejected. |
| `RoleBasedAccessIT` (B) | A customer can't assign, close, view others' tickets or see internal comments; an agent can't delete or create users; admin can. |
| `AuthenticationIT` (B) | Missing, malformed, expired, wrong-signature and **tampered `org` claim** tokens → 401; refresh token can't be used as an access token. |
| `TicketWorkflowIT` (B) | Search/filter/sort/paging, status/assignment changes are audited, stale `version` → 409, validation and invalid sort → 400, page size capped at 100. |
| `TicketServiceTest` (B) | Unit tests: sort whitelist, default sort, every load scoped to the caller's org. |

CI (`.github/workflows/ci.yml`) runs on push and PR. It runs both backend suites with Testcontainers on `ubuntu-latest`, builds both frontends, runs `terraform fmt` and `validate`, and builds all four Docker images (no push; an OIDC/ECR push step is described in a comment).

---

## Interview demo script

### Flagship A — "Two customers, one keyboard" (~5 min)
1. **Set the scene.** Open http://localhost:3001 → *Products*. Point out "Limited Edition Mechanical Keyboard" (SKU `DEMO-LAST-ONE`, stock **1**).
2. Open **⚡ Race demo**. The page logs in **Alice** and **Bob** as two independent sessions, each with its own JWT.
3. Click **Reset stock to 1 (admin)**. This calls `POST /api/admin/demo/reset-race` with the admin token.
4. Click **🏁 Race!** Both checkouts fire in the same tick (`Promise.all`), each with its own `Idempotency-Key`.
   - One panel shows **HTTP 201 Created – Order #N**.
   - The other shows **HTTP 409 OUT_OF_STOCK**.
   - Stock shows **0**.
   - Explain the conditional `UPDATE … WHERE stock >= qty`: the row lock serializes the two transactions, and the second sees `stock = 0`, so it updates 0 rows and rolls back.
5. Click **↻ Retry same checkout (same key)** on the winner. The response is **HTTP 200** with the **same order id**, tagged "Idempotent replay". The winner's order count does not change and stock stays 0.
   - Explain the unique constraint `(user_id, idempotency_key)` and why a network retry or double-click must never charge twice.
6. Retry on the loser: still 409 (no stock). Optional: Admin → set stock to 5, then the loser's retry succeeds.
7. **Show the proof in code:** `CheckoutConcurrencyIT` uses a `CountDownLatch` to start both requests together against a real Postgres. Mention it runs in CI on every push.
8. **Show the guardrails:** in Swagger, submit a checkout without an `Idempotency-Key` → 400 problem+json; call `/api/admin/products` as Alice → 403; send a negative price → 400 with `errors[]`.

### Flagship B — "Tenant walls and role boundaries" (~6 min)
1. Open http://localhost:3002 and click **Acme → Agent**. The toolbar shows the org (*Acme Corp*) and role chip (*AGENT*).
2. **Search, filter, paging:** type "portal" (debounced server search); filter Status = WAITING_ON_CUSTOMER and Assignee = *Unassigned* or *Assigned to me*; sort by Priority; change the page size. All of this is server-side (`Pageable`, with a whitelisted sort field).
3. Open a ticket:
   - change **Status**, **Priority** (sends `version` → 409 on concurrent edit) and **Assignee**;
   - add an **internal note**.
   - The **Audit history** timeline updates with who / what / old → new / when.
4. Log out, then log in as **Acme → Customer**:
   - only their own tickets are listed;
   - no Manage panel, no audit view;
   - the internal note is hidden (filtered server-side, not just in the UI).
5. **IDOR attempt:** while logged in as **Globex → Agent**, change the URL to an Acme ticket id, e.g. `/tickets/1` → "Ticket not found" (API 404). Then show the same request in Swagger or curl.
6. **Tampered token:** decode the JWT on jwt.io, change `"org"` to the other org's id, re-sign it with any key, and send it → 401. Then walk through `AuthenticationIT.tamperedOrgClaim` / `validSignatureButWrongOrgClaim` and `TenantJwtAuthenticationConverter`. Even a validly signed token with the wrong org is rejected, because the claim is checked against the DB.
7. **Role escalation:** as an Agent, call `DELETE /api/tickets/{id}` → 403. As Admin → 204. The audit row is kept even though the ticket is gone (no FK on `audit_events.ticket_id`).
8. **Close with the test matrix:** `TenantIsolationIT`, `RoleBasedAccessIT`, `AuthenticationIT`. These negative tests are part of CI, so a regression in authorization breaks the build.

---

## Security notes
- No real secrets are in the repo. `.env`, `*.tfvars` and Terraform state are git-ignored. Demo passwords exist only in seed migrations for local demos; remove or replace V2 seed data for real deployments.
- Production settings:
  - `COOKIE_SECURE=true` with HTTPS;
  - JWT key pair from Secrets Manager (see `infra/terraform/ecs.tf`);
  - `CORS_ALLOWED_ORIGINS` limited to the real UI origin.
- Passwords are hashed with BCrypt. Unknown emails and wrong passwords return the same 401.

## AWS (Terraform skeleton)
See [`infra/terraform/README.md`](infra/terraform/README.md). It is a placeholder skeleton: `terraform validate` passes, but it has never been applied to a real account.
