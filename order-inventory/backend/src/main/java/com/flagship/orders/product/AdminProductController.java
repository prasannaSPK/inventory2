package com.flagship.orders.product;

import com.flagship.orders.product.ProductDtos.CreateProductRequest;
import com.flagship.orders.product.ProductDtos.ProductDto;
import com.flagship.orders.product.ProductDtos.StockUpdateRequest;
import com.flagship.orders.product.ProductDtos.UpdateProductRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/products")
@PreAuthorize("hasRole('ADMIN')") // defence in depth on top of the URL rule
@Tag(name = "Admin - Products")
public class AdminProductController {

    private final ProductService service;

    public AdminProductController(ProductService service) {
        this.service = service;
    }

    @GetMapping
    public Page<ProductDto> all(@PageableDefault(size = 50, sort = "id") Pageable pageable) {
        return service.findAll(pageable).map(ProductDto::from);
    }

    @PostMapping
    public ResponseEntity<ProductDto> create(@Valid @RequestBody CreateProductRequest req) {
        Product p = service.create(req);
        return ResponseEntity.created(URI.create("/api/products/" + p.getId())).body(ProductDto.from(p));
    }

    @PutMapping("/{id}")
    public ProductDto update(@PathVariable long id, @Valid @RequestBody UpdateProductRequest req) {
        return ProductDto.from(service.update(id, req));
    }

    @PatchMapping("/{id}/stock")
    public ProductDto setStock(@PathVariable long id, @Valid @RequestBody StockUpdateRequest req) {
        return ProductDto.from(service.setStock(id, req.stock()));
    }
}
