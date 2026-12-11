package com.flagship.orders.demo;

import com.flagship.orders.product.ProductDtos.ProductDto;
import com.flagship.orders.product.ProductRepository;
import com.flagship.orders.product.ProductService;
import com.flagship.orders.error.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Helpers for the interview race-condition demo. */
@RestController
@RequestMapping("/api")
@Tag(name = "Demo")
public class DemoController {

    private final ProductService productService;
    private final ProductRepository products;
    private final String raceSku;

    public DemoController(ProductService productService, ProductRepository products,
                          @Value("${app.demo.race-product-sku}") String raceSku) {
        this.productService = productService;
        this.products = products;
        this.raceSku = raceSku;
    }

    @Operation(summary = "The product used by the race demo (public)")
    @GetMapping("/products/demo/race-product")
    public ProductDto raceProduct() {
        return products.findBySku(raceSku).map(ProductDto::from)
                .orElseThrow(() -> ApiException.notFound("Product", raceSku));
    }

    @Operation(summary = "ADMIN: reset the race-demo product's stock (default 1)")
    @PostMapping("/admin/demo/reset-race")
    @PreAuthorize("hasRole('ADMIN')")
    public ProductDto reset(@RequestParam(defaultValue = "1") int stock) {
        if (stock < 0 || stock > 1000) {
            throw ApiException.badRequest("INVALID_STOCK", "stock must be between 0 and 1000");
        }
        return ProductDto.from(productService.setStockBySku(raceSku, stock));
    }
}
