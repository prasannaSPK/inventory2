package com.flagship.orders.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {
    private OrderDtos() {
    }

    public record CheckoutLine(@NotNull Long productId, @NotNull @Min(1) @Max(100) Integer quantity) {
    }

    /** If {@code items} is empty/absent the customer's server-side cart is checked out. */
    public record CheckoutRequest(@Valid @Size(max = 50) List<CheckoutLine> items) {
        public boolean hasExplicitItems() {
            return items != null && !items.isEmpty();
        }
    }

    public record OrderItemDto(Long productId, String productName, BigDecimal unitPrice, int quantity,
                               BigDecimal lineTotal) {
    }

    public record OrderDto(Long id, Long userId, String status, BigDecimal total, String idempotencyKey,
                           Instant createdAt, List<OrderItemDto> items) {
        public static OrderDto from(CustomerOrder o) {
            return new OrderDto(o.getId(), o.getUserId(), o.getStatus().name(), o.getTotal(), o.getIdempotencyKey(),
                    o.getCreatedAt(), o.getItems().stream()
                    .map(i -> new OrderItemDto(i.getProductId(), i.getProductName(), i.getUnitPrice(),
                            i.getQuantity(), i.lineTotal()))
                    .toList());
        }
    }

    public record OrderSummaryDto(Long id, String status, BigDecimal total, Instant createdAt) {
        public static OrderSummaryDto from(CustomerOrder o) {
            return new OrderSummaryDto(o.getId(), o.getStatus().name(), o.getTotal(), o.getCreatedAt());
        }
    }
}
