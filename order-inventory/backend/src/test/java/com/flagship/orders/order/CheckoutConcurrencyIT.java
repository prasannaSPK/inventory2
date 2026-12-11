package com.flagship.orders.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.flagship.orders.support.AbstractIntegrationTest;
import com.flagship.orders.support.TestApi;
import com.flagship.orders.support.TestApi.Resp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The interview demo, as an automated test: two customers try to buy the LAST unit at the same
 * instant; exactly one wins, the other gets 409 OUT_OF_STOCK; retries are idempotent.
 */
class CheckoutConcurrencyIT extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    TestApi api;
    String alice;
    String bob;
    String admin;
    long raceProductId;

    @BeforeEach
    void setUp() {
        api = api();
        alice = api.login("alice@shop.test");
        bob = api.login("bob@shop.test");
        admin = api.login("admin@shop.test");
        Resp reset = api.post("/api/admin/demo/reset-race?stock=1", admin, null);
        assertThat(reset.status()).isEqualTo(200);
        raceProductId = reset.body().get("id").asLong();
    }

    @Test
    @DisplayName("Two concurrent checkouts for the final item -> exactly one 201, one 409 OUT_OF_STOCK")
    void twoCustomersRaceForLastItem() throws Exception {
        long ordersBefore = countOrders();
        Map<String, Object> body = Map.of("items", List.of(Map.of("productId", raceProductId, "quantity", 1)));

        List<Resp> results = runConcurrently(List.of(
                () -> api.checkout(alice, "race-alice-" + UUID.randomUUID(), body),
                () -> api.checkout(bob, "race-bob-" + UUID.randomUUID(), body)));

        assertThat(results).extracting(Resp::status).containsExactlyInAnyOrder(201, 409);
        Resp loser = results.stream().filter(r -> r.status() == 409).findFirst().orElseThrow();
        assertThat(loser.body().get("code").asText()).isEqualTo("OUT_OF_STOCK");
        assertThat(loser.body().get("available").asInt()).isZero();

        assertThat(stockOf(raceProductId)).isZero();
        assertThat(countOrders()).isEqualTo(ordersBefore + 1);
    }

    @Test
    @DisplayName("Retrying the successful checkout with the same Idempotency-Key returns the same order, no duplicate")
    void retryIsIdempotent() {
        Map<String, Object> body = Map.of("items", List.of(Map.of("productId", raceProductId, "quantity", 1)));
        String key = "retry-" + UUID.randomUUID();

        Resp first = api.checkout(alice, key, body);
        assertThat(first.status()).isEqualTo(201);
        assertThat(first.header("Idempotent-Replayed")).isEqualTo("false");
        long orderId = first.body().get("id").asLong();
        long ordersAfterFirst = countOrders();

        // Stock is now 0 - a non-idempotent implementation would answer 409 here or create a second order.
        Resp retry = api.checkout(alice, key, body);
        assertThat(retry.status()).isEqualTo(200);
        assertThat(retry.header("Idempotent-Replayed")).isEqualTo("true");
        assertThat(retry.body().get("id").asLong()).isEqualTo(orderId);

        assertThat(countOrders()).isEqualTo(ordersAfterFirst);
        assertThat(stockOf(raceProductId)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from orders where idempotency_key = ?", Long.class, key))
                .isEqualTo(1L);
    }

    @Test
    @DisplayName("Concurrent duplicate submissions with the same key create exactly one order and reserve stock once")
    void concurrentSameKeyRetries() throws Exception {
        api.post("/api/admin/demo/reset-race?stock=5", admin, null);
        Map<String, Object> body = Map.of("items", List.of(Map.of("productId", raceProductId, "quantity", 1)));
        String key = "double-click-" + UUID.randomUUID();

        List<Callable<Resp>> calls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            calls.add(() -> api.checkout(alice, key, body));
        }
        List<Resp> results = runConcurrently(calls);

        assertThat(results).extracting(Resp::status).allMatch(s -> s == 200 || s == 201);
        assertThat(results).filteredOn(r -> r.status() == 201).hasSize(1);
        assertThat(results).extracting(r -> r.body().get("id").asLong()).containsOnly(results.get(0).body().get("id").asLong());
        assertThat(stockOf(raceProductId)).isEqualTo(4);
    }

    @Test
    @DisplayName("Stress: 12 buyers, 3 units -> exactly 3 orders and stock never negative")
    void manyBuyersNeverOversell() throws Exception {
        api.post("/api/admin/demo/reset-race?stock=3", admin, null);
        Map<String, Object> body = Map.of("items", List.of(Map.of("productId", raceProductId, "quantity", 1)));
        List<Callable<Resp>> calls = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            String token = i % 2 == 0 ? alice : bob;
            calls.add(() -> api.checkout(token, "stress-" + UUID.randomUUID(), body));
        }
        List<Resp> results = runConcurrently(calls);

        assertThat(results).filteredOn(r -> r.status() == 201).hasSize(3);
        assertThat(results).filteredOn(r -> r.status() == 409).hasSize(9);
        assertThat(stockOf(raceProductId)).isZero();
    }

    @Test
    @DisplayName("Same key with a different payload is rejected with 422")
    void keyReuseWithDifferentPayload() {
        api.post("/api/admin/demo/reset-race?stock=5", admin, null);
        String key = "reuse-" + UUID.randomUUID();
        assertThat(api.checkout(alice, key, Map.of("items", List.of(Map.of("productId", raceProductId, "quantity", 1))))
                .status()).isEqualTo(201);
        Resp r = api.checkout(alice, key, Map.of("items", List.of(Map.of("productId", raceProductId, "quantity", 2))));
        assertThat(r.status()).isEqualTo(422);
        assertThat(r.body().get("code").asText()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }

    @Test
    @DisplayName("Multi-line order rolls back earlier stock reservations when a later line is out of stock")
    void multiLineRollback() {
        long mouseId = jdbc.queryForObject("select id from products where sku='MOUSE-001'", Long.class);
        long webcamId = jdbc.queryForObject("select id from products where sku='WEBCAM-HD'", Long.class); // stock 0
        int mouseBefore = stockOf(mouseId);

        Resp r = api.checkout(bob, "rollback-" + UUID.randomUUID(), Map.of("items", List.of(
                Map.of("productId", mouseId, "quantity", 2),
                Map.of("productId", webcamId, "quantity", 1))));

        assertThat(r.status()).isEqualTo(409);
        assertThat(stockOf(mouseId)).isEqualTo(mouseBefore);
    }

    @Test
    @DisplayName("Cart checkout creates an order from the cart and empties it")
    void cartCheckout() {
        long mouseId = jdbc.queryForObject("select id from products where sku='MOUSE-001'", Long.class);
        assertThat(api.send("PUT", "/api/cart/items/" + mouseId, bob, Map.of("quantity", 2), Map.of()).status())
                .isEqualTo(200);
        String key = "cart-" + UUID.randomUUID();
        Resp r = api.checkout(bob, key, null);
        assertThat(r.status()).isEqualTo(201);
        assertThat(r.body().get("items").get(0).get("quantity").asInt()).isEqualTo(2);
        assertThat(api.get("/api/cart", bob).body().get("items")).isEmpty();
        // retry of a cart checkout still replays even though the cart is now empty
        assertThat(api.checkout(bob, key, null).status()).isEqualTo(200);
    }

    private <T> List<T> runConcurrently(List<Callable<T>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await(); // start gate: release all threads at the same instant
                    return task.call();
                }));
            }
            ready.await();
            go.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> f : futures) {
                results.add(f.get());
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private int stockOf(long productId) {
        return jdbc.queryForObject("select stock from products where id = ?", Integer.class, productId);
    }

    private long countOrders() {
        return jdbc.queryForObject("select count(*) from orders", Long.class);
    }
}
