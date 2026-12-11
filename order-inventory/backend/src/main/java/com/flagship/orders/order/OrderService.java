package com.flagship.orders.order;

import com.flagship.orders.cart.CartRepository;
import com.flagship.orders.error.ApiException;
import com.flagship.orders.order.OrderDtos.CheckoutLine;
import com.flagship.orders.order.OrderDtos.CheckoutRequest;
import com.flagship.orders.order.OrderDtos.OrderDto;
import com.flagship.orders.product.Product;
import com.flagship.orders.product.ProductRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Checkout = one database transaction that
 * <ol>
 *   <li>atomically reserves stock with a conditional UPDATE per line (sorted by product id to
 *       avoid deadlocks between multi-item orders),</li>
 *   <li>inserts the order guarded by UNIQUE(user_id, idempotency_key),</li>
 *   <li>clears the cart (cart checkouts only).</li>
 * </ol>
 * Any failure (out of stock, duplicate key, unknown product) rolls the whole thing back, so stock
 * reserved for earlier lines is released.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    public record CheckoutResult(OrderDto order, boolean replayed) {
    }

    private final OrderRepository orders;
    private final ProductRepository products;
    private final CartRepository cart;
    private final TransactionTemplate tx;

    public OrderService(OrderRepository orders, ProductRepository products, CartRepository cart,
                        PlatformTransactionManager txManager) {
        this.orders = orders;
        this.products = products;
        this.cart = cart;
        this.tx = new TransactionTemplate(txManager);
    }

    public CheckoutResult checkout(long userId, String idempotencyKey, CheckoutRequest request) {
        boolean explicit = request != null && request.hasExplicitItems();
        String explicitHash = explicit ? RequestHasher.hash(RequestHasher.normalize(request.items())) : null;

        // 1) Fast path: this key was already processed -> return the original order (no side effects).
        Optional<CustomerOrder> existing = orders.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
        if (existing.isPresent()) {
            return replay(existing.get(), explicitHash);
        }

        // 2) Process in a single transaction.
        try {
            CustomerOrder created = tx.execute(status -> placeOrder(userId, idempotencyKey, request, explicit));
            log.info("Order {} created for user {} (key={})", created.getId(), userId, idempotencyKey);
            return new CheckoutResult(OrderDto.from(created), false);
        } catch (DataIntegrityViolationException e) {
            // 3) A concurrent request with the SAME key committed first. Our transaction was rolled
            //    back (including the stock decrement), so just return the winner's order.
            return orders.findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                    .map(o -> replay(o, explicitHash))
                    .orElseThrow(() -> e);
        }
    }

    private CustomerOrder placeOrder(long userId, String key, CheckoutRequest request, boolean explicit) {
        List<CheckoutLine> lines = explicit ? request.items() : cartLines(userId);
        if (lines.isEmpty()) {
            throw ApiException.badRequest("EMPTY_CART", "Nothing to check out: the cart is empty");
        }
        List<CheckoutLine> normalized = RequestHasher.normalize(lines); // sorted by product id
        CustomerOrder order = new CustomerOrder(userId, key, RequestHasher.hash(normalized));

        for (CheckoutLine line : normalized) {
            int updated = products.decrementStock(line.productId(), line.quantity());
            Product product = products.findById(line.productId())
                    .filter(Product::isActive)
                    .orElseThrow(() -> ApiException.notFound("Product", line.productId()));
            if (updated == 0) {
                throw ApiException.conflict("OUT_OF_STOCK",
                        "Insufficient stock for '" + product.getName() + "'",
                        Map.of("productId", product.getId(), "requested", line.quantity(),
                                "available", product.getStock()));
            }
            order.addItem(new OrderItem(product.getId(), product.getName(), product.getPrice(), line.quantity()));
        }

        CustomerOrder saved = orders.saveAndFlush(order); // unique-key violation surfaces here
        if (!explicit) {
            cart.deleteByUserId(userId);
        }
        return saved;
    }

    private List<CheckoutLine> cartLines(long userId) {
        return cart.findByUserIdWithProduct(userId).stream()
                .map(c -> new CheckoutLine(c.getProduct().getId(), c.getQuantity()))
                .toList();
    }

    private CheckoutResult replay(CustomerOrder order, String explicitHash) {
        if (explicitHash != null && !explicitHash.equals(order.getRequestHash())) {
            throw ApiException.unprocessable("IDEMPOTENCY_KEY_REUSED",
                    "Idempotency-Key was already used with a different request payload");
        }
        log.info("Idempotent replay of order {} (key={})", order.getId(), order.getIdempotencyKey());
        return new CheckoutResult(OrderDto.from(order), true);
    }

    @Transactional(readOnly = true)
    public Page<CustomerOrder> myOrders(long userId, Pageable pageable) {
        return orders.findByUserId(userId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<CustomerOrder> allOrders(Pageable pageable) {
        return orders.findAll(pageable);
    }

    /** Customers only see their own orders; others' ids return 404 (no existence leak). */
    @Transactional(readOnly = true)
    public OrderDto get(long orderId, long userId, boolean admin) {
        Optional<CustomerOrder> order = admin ? orders.findWithItemsById(orderId) : orders.findByIdAndUserId(orderId, userId);
        return order.map(OrderDto::from).orElseThrow(() -> ApiException.notFound("Order", orderId));
    }
}
