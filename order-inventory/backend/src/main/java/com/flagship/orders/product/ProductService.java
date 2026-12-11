package com.flagship.orders.product;

import com.flagship.orders.error.ApiException;
import com.flagship.orders.product.ProductDtos.CreateProductRequest;
import com.flagship.orders.product.ProductDtos.UpdateProductRequest;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository products;

    public ProductService(ProductRepository products) {
        this.products = products;
    }

    @Transactional(readOnly = true)
    public Page<Product> search(String q, Pageable pageable) {
        return products.searchActive(q == null || q.isBlank() ? null : q.trim(), pageable);
    }

    @Transactional(readOnly = true)
    public Page<Product> findAll(Pageable pageable) {
        return products.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Product get(long id) {
        return products.findById(id).orElseThrow(() -> ApiException.notFound("Product", id));
    }

    @Transactional
    public Product create(CreateProductRequest req) {
        if (products.findBySku(req.sku()).isPresent()) {
            throw ApiException.conflict("SKU_TAKEN", "SKU " + req.sku() + " already exists", null);
        }
        return products.save(new Product(req.sku(), req.name(), req.description(), req.price(), req.stock()));
    }

    /**
     * Optimistic locking: the client sends the version it last read. If someone else changed the
     * product in the meantime we reject with 409 instead of silently overwriting their change.
     * Hibernate's @Version check also guards the window between this read and the flush.
     */
    @Transactional
    public Product update(long id, UpdateProductRequest req) {
        Product p = get(id);
        if (p.getVersion() != req.version()) {
            throw ApiException.conflict("CONCURRENT_MODIFICATION",
                    "Product was modified by someone else. Reload and try again.",
                    Map.of("currentVersion", p.getVersion()));
        }
        p.setName(req.name());
        p.setDescription(req.description());
        p.setPrice(req.price());
        p.setActive(req.active());
        return products.saveAndFlush(p);
    }

    @Transactional
    public Product setStock(long id, int stock) {
        Product p = get(id);
        p.setStock(stock);
        return products.saveAndFlush(p);
    }

    @Transactional
    public Product setStockBySku(String sku, int stock) {
        Product p = products.findBySku(sku).orElseThrow(() -> ApiException.notFound("Product", sku));
        p.setActive(true);
        p.setStock(stock);
        return products.saveAndFlush(p);
    }
}
