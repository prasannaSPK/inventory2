package com.flagship.orders.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.flagship.orders.support.AbstractIntegrationTest;
import com.flagship.orders.support.TestApi;
import com.flagship.orders.support.TestApi.Resp;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ApiSecurityAndValidationIT extends AbstractIntegrationTest {

    TestApi api;
    String alice;
    String bob;
    String admin;

    @BeforeEach
    void setUp() {
        api = api();
        alice = api.login("alice@shop.test");
        bob = api.login("bob@shop.test");
        admin = api.login("admin@shop.test");
    }

    @Test
    void productsArePublic() {
        Resp r = api.get("/api/products?size=5", null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("content").size()).isPositive();
    }

    @Test
    void checkoutWithoutTokenIs401() {
        Resp r = api.checkout(null, "no-token-key-1", Map.of());
        assertThat(r.status()).isEqualTo(401);
        assertThat(r.body().get("code").asText()).isEqualTo("UNAUTHORIZED");
    }

    @Test
    void garbageTokenIs401() {
        assertThat(api.get("/api/orders", "not.a.jwt").status()).isEqualTo(401);
    }

    @Test
    void wrongPasswordIs401() {
        Resp r = api.post("/api/auth/login", null, Map.of("email", "alice@shop.test", "password", "nope-nope"));
        assertThat(r.status()).isEqualTo(401);
        assertThat(r.body().get("code").asText()).isEqualTo("INVALID_CREDENTIALS");
    }

    @Test
    void customerCannotUseAdminEndpoints() {
        assertThat(api.post("/api/admin/demo/reset-race", alice, null).status()).isEqualTo(403);
        assertThat(api.post("/api/admin/products", alice, Map.of("sku", "X-1", "name", "x", "price", 1, "stock", 1))
                .status()).isEqualTo(403);
    }

    @Test
    void adminCannotCheckout() {
        assertThat(api.checkout(admin, "admin-key-" + UUID.randomUUID(), Map.of()).status()).isEqualTo(403);
    }

    @Test
    void missingIdempotencyKeyIs400() {
        Resp r = api.checkout(alice, null, Map.of("items", List.of(Map.of("productId", 1, "quantity", 1))));
        assertThat(r.status()).isEqualTo(400);
    }

    @Test
    void invalidQuantityIs400WithFieldErrors() {
        Resp r = api.checkout(alice, "bad-qty-" + UUID.randomUUID(),
                Map.of("items", List.of(Map.of("productId", 1, "quantity", 0))));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("code").asText()).isEqualTo("VALIDATION_FAILED");
        assertThat(r.body().get("errors").get(0).get("field").asText()).contains("quantity");
    }

    @Test
    void invalidProductPayloadIs400() {
        Resp r = api.post("/api/admin/products", admin, Map.of("sku", "lower case", "name", "", "price", -1, "stock", -5));
        assertThat(r.status()).isEqualTo(400);
        assertThat(r.body().get("errors").size()).isGreaterThanOrEqualTo(4);
    }

    @Test
    void staleVersionOnProductUpdateIs409() {
        Resp created = api.post("/api/admin/products", admin, Map.of("sku", "OPT-" + System.nanoTime() % 100000,
                "name", "Opt lock", "price", 10, "stock", 3));
        assertThat(created.status()).isEqualTo(201);
        long id = created.body().get("id").asLong();
        long version = created.body().get("version").asLong();

        Map<String, Object> edit = Map.of("name", "Edited by admin #1", "price", 11, "active", true, "version", version);
        assertThat(api.send("PUT", "/api/admin/products/" + id, admin, edit, Map.of()).status()).isEqualTo(200);

        Map<String, Object> staleEdit = Map.of("name", "Edited by admin #2", "price", 12, "active", true, "version", version);
        Resp stale = api.send("PUT", "/api/admin/products/" + id, admin, staleEdit, Map.of());
        assertThat(stale.status()).isEqualTo(409);
        assertThat(stale.body().get("code").asText()).isEqualTo("CONCURRENT_MODIFICATION");
    }

    @Test
    void customerCannotReadAnotherCustomersOrder() {
        api.post("/api/admin/demo/reset-race?stock=1", admin, null);
        long productId = api.get("/api/products/demo/race-product", null).body().get("id").asLong();
        Resp order = api.checkout(alice, "idor-" + UUID.randomUUID(),
                Map.of("items", List.of(Map.of("productId", productId, "quantity", 1))));
        assertThat(order.status()).isEqualTo(201);
        long orderId = order.body().get("id").asLong();

        assertThat(api.get("/api/orders/" + orderId, alice).status()).isEqualTo(200);
        assertThat(api.get("/api/orders/" + orderId, bob).status()).isEqualTo(404);
        assertThat(api.get("/api/orders/" + orderId, admin).status()).isEqualTo(200);
    }
}
