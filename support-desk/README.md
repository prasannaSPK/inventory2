# Flagship B – Multi-Tenant Support Desk

Angular 19 + Angular Material → Spring Boot 3 (Java 21) → PostgreSQL (Flyway).

- `backend/` – REST API on port 8082. Swagger: `/swagger-ui.html`.
  - Key classes: `security/TenantJwtAuthenticationConverter` (org claim verified against the DB), `security/CurrentUser`, `ticket/TicketService` (org-scoped queries, `@PreAuthorize`), `audit/AuditService`.
  - Negative security tests: `TenantIsolationIT`, `RoleBasedAccessIT`, `AuthenticationIT`, plus `TicketWorkflowIT`.
- `frontend/` – login, ticket list (search/filters/server-side paging and sort), ticket detail with comments and audit timeline, role-aware UI, JWT interceptor with silent refresh.

Run, test and demo instructions are in the [root README](../README.md).
