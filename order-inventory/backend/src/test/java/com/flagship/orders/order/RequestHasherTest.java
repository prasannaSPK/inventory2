package com.flagship.orders.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.flagship.orders.order.OrderDtos.CheckoutLine;
import java.util.List;
import org.junit.jupiter.api.Test;

class RequestHasherTest {

    @Test
    void normalizeMergesDuplicatesAndSortsByProductId() {
        List<CheckoutLine> n = RequestHasher.normalize(List.of(
                new CheckoutLine(5L, 1), new CheckoutLine(2L, 3), new CheckoutLine(5L, 2)));
        assertThat(n).containsExactly(new CheckoutLine(2L, 3), new CheckoutLine(5L, 3));
    }

    @Test
    void hashIsOrderIndependentAndPayloadSensitive() {
        String a = RequestHasher.hash(RequestHasher.normalize(List.of(new CheckoutLine(1L, 1), new CheckoutLine(2L, 2))));
        String b = RequestHasher.hash(RequestHasher.normalize(List.of(new CheckoutLine(2L, 2), new CheckoutLine(1L, 1))));
        String c = RequestHasher.hash(RequestHasher.normalize(List.of(new CheckoutLine(1L, 2), new CheckoutLine(2L, 2))));
        assertThat(a).isEqualTo(b).hasSize(64);
        assertThat(a).isNotEqualTo(c);
    }
}
