# Flagship A – Order & Inventory Manager

React + TypeScript (Vite) → Spring Boot 3 (Java 21) → PostgreSQL (Flyway).

- `backend/` – REST API on port 8081. Swagger: `/swagger-ui.html`.
  - Key classes: `order/OrderService` (transactional, idempotent checkout), `product/ProductRepository#decrementStock` (atomic conditional update), `error/ApiExceptionHandler` (problem+json).
  - Tests: `order/CheckoutConcurrencyIT`, `security/ApiSecurityAndValidationIT`, plus unit tests.
- `frontend/` – shop (products, cart, orders, admin) and the `/race-demo` page.

Run, test and demo instructions are in the [root README](../README.md).
