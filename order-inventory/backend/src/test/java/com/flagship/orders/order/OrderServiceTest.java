package com.flagship.orders.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.flagship.orders.cart.CartRepository;
import com.flagship.orders.error.ApiException;
import com.flagship.orders.order.OrderDtos.CheckoutLine;
import com.flagship.orders.order.OrderDtos.CheckoutRequest;
import com.flagship.orders.product.ProductRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

class OrderServiceTest {

    OrderRepository orders = mock(OrderRepository.class);
    ProductRepository products = mock(ProductRepository.class);
    CartRepository cart = mock(CartRepository.class);
    OrderService service;

    @BeforeEach
    void setUp() {
        service = new OrderService(orders, products, cart, mock(PlatformTransactionManager.class));
    }

    @Test
    void existingKeyWithSamePayloadReplaysWithoutTouchingStock() {
        List<CheckoutLine> lines = List.of(new CheckoutLine(1L, 1));
        CustomerOrder existing = new CustomerOrder(7L, "key-12345", RequestHasher.hash(lines));
        existing.addItem(new OrderItem(1L, "Keyboard", new BigDecimal("249.00"), 1));
        when(orders.findByUserIdAndIdempotencyKey(7L, "key-12345")).thenReturn(Optional.of(existing));

        var result = service.checkout(7L, "key-12345", new CheckoutRequest(lines));

        assertThat(result.replayed()).isTrue();
        assertThat(result.order().total()).isEqualByComparingTo("249.00");
        verify(products, never()).decrementStock(any(Long.class), any(Integer.class));
    }

    @Test
    void existingKeyWithDifferentPayloadIsRejected() {
        CustomerOrder existing = new CustomerOrder(7L, "key-12345",
                RequestHasher.hash(List.of(new CheckoutLine(1L, 1))));
        when(orders.findByUserIdAndIdempotencyKey(7L, "key-12345")).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.checkout(7L, "key-12345",
                new CheckoutRequest(List.of(new CheckoutLine(1L, 2)))))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "IDEMPOTENCY_KEY_REUSED");
    }
}
