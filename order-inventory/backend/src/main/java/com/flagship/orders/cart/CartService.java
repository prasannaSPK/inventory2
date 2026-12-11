package com.flagship.orders.cart;

import com.flagship.orders.error.ApiException;
import com.flagship.orders.product.Product;
import com.flagship.orders.product.ProductRepository;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

    public record CartLine(Long productId, String sku, String name, BigDecimal unitPrice, int quantity,
                           int available, BigDecimal lineTotal) {
    }

    public record CartView(List<CartLine> items, BigDecimal total) {
    }

    private final CartRepository cart;
    private final ProductRepository products;

    public CartService(CartRepository cart, ProductRepository products) {
        this.cart = cart;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public CartView view(long userId) {
        List<CartLine> lines = cart.findByUserIdWithProduct(userId).stream().map(c -> {
            Product p = c.getProduct();
            return new CartLine(p.getId(), p.getSku(), p.getName(), p.getPrice(), c.getQuantity(), p.getStock(),
                    p.getPrice().multiply(BigDecimal.valueOf(c.getQuantity())));
        }).toList();
        BigDecimal total = lines.stream().map(CartLine::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CartView(lines, total);
    }

    /** Sets (not increments) the quantity - PUT semantics make retries safe. */
    @Transactional
    public CartView setQuantity(long userId, long productId, int quantity) {
        Product product = products.findById(productId)
                .filter(Product::isActive)
                .orElseThrow(() -> ApiException.notFound("Product", productId));
        cart.findByUserIdAndProductId(userId, productId).ifPresentOrElse(
                item -> item.setQuantity(quantity),
                () -> cart.save(new CartItem(userId, product, quantity)));
        return view(userId);
    }

    @Transactional
    public CartView remove(long userId, long productId) {
        cart.findByUserIdAndProductId(userId, productId).ifPresent(cart::delete);
        return view(userId);
    }

    @Transactional
    public void clear(long userId) {
        cart.deleteByUserId(userId);
    }
}
