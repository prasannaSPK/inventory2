package com.flagship.orders.cart;

import com.flagship.orders.cart.CartService.CartView;
import com.flagship.orders.security.CurrentUser;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
@Tag(name = "Cart")
public class CartController {

    public record QuantityRequest(@NotNull @Min(1) @Max(100) Integer quantity) {
    }

    private final CartService service;

    public CartController(CartService service) {
        this.service = service;
    }

    @GetMapping
    public CartView get(@AuthenticationPrincipal Jwt jwt) {
        return service.view(CurrentUser.id(jwt));
    }

    @PutMapping("/items/{productId}")
    public CartView setItem(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId,
                            @Valid @RequestBody QuantityRequest req) {
        return service.setQuantity(CurrentUser.id(jwt), productId, req.quantity());
    }

    @DeleteMapping("/items/{productId}")
    public CartView removeItem(@AuthenticationPrincipal Jwt jwt, @PathVariable long productId) {
        return service.remove(CurrentUser.id(jwt), productId);
    }

    @DeleteMapping
    public ResponseEntity<Void> clear(@AuthenticationPrincipal Jwt jwt) {
        service.clear(CurrentUser.id(jwt));
        return ResponseEntity.noContent().build();
    }
}
