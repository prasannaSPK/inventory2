package com.flagship.orders.product;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public final class ProductDtos {
    private ProductDtos() {
    }

    public record ProductDto(Long id, String sku, String name, String description, BigDecimal price,
                             int stock, boolean active, long version, Instant updatedAt) {
        public static ProductDto from(Product p) {
            return new ProductDto(p.getId(), p.getSku(), p.getName(), p.getDescription(), p.getPrice(),
                    p.getStock(), p.isActive(), p.getVersion(), p.getUpdatedAt());
        }
    }

    public record CreateProductRequest(
            @NotBlank @Size(max = 64) @Pattern(regexp = "[A-Z0-9-]+", message = "must be upper-case letters, digits or '-'")
            String sku,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @NotNull @PositiveOrZero Integer stock) {
    }

    /** {@code version} must match the current row version (optimistic locking). */
    public record UpdateProductRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description,
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal price,
            @NotNull Boolean active,
            @NotNull @Min(0) Long version) {
    }

    public record StockUpdateRequest(@NotNull @PositiveOrZero Integer stock) {
    }
}
