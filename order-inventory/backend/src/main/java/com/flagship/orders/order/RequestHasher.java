package com.flagship.orders.order;

import com.flagship.orders.order.OrderDtos.CheckoutLine;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Normalises checkout lines (merge duplicates, sort by product id) and fingerprints them so a
 * re-used Idempotency-Key with a DIFFERENT payload can be detected and rejected.
 */
public final class RequestHasher {

    private RequestHasher() {
    }

    public static List<CheckoutLine> normalize(List<CheckoutLine> lines) {
        Map<Long, Integer> merged = new TreeMap<>();
        for (CheckoutLine l : lines) {
            merged.merge(l.productId(), l.quantity(), Integer::sum);
        }
        return merged.entrySet().stream().map(e -> new CheckoutLine(e.getKey(), e.getValue())).toList();
    }

    public static String hash(List<CheckoutLine> normalizedLines) {
        String canonical = normalizedLines.stream()
                .map(l -> l.productId() + "x" + l.quantity())
                .collect(Collectors.joining(","));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
