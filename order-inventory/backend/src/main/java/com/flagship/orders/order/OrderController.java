package com.flagship.orders.order;

import com.flagship.orders.order.OrderDtos.CheckoutRequest;
import com.flagship.orders.order.OrderDtos.OrderDto;
import com.flagship.orders.order.OrderDtos.OrderSummaryDto;
import com.flagship.orders.order.OrderService.CheckoutResult;
import com.flagship.orders.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Orders")
public class OrderController {

    private final OrderService service;

    public OrderController(OrderService service) {
        this.service = service;
    }

    @Operation(summary = "Checkout (transactional + idempotent)",
            description = "201 = new order, 200 = idempotent replay of the original order (header "
                    + "Idempotent-Replayed: true), 409 OUT_OF_STOCK, 422 IDEMPOTENCY_KEY_REUSED.")
    @PostMapping("/api/orders/checkout")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<OrderDto> checkout(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader("Idempotency-Key")
            @NotBlank @Size(min = 8, max = 100) @Pattern(regexp = "[A-Za-z0-9_\\-:.]+") String idempotencyKey,
            @Valid @RequestBody(required = false) CheckoutRequest request) {
        CheckoutResult result = service.checkout(CurrentUser.id(jwt), idempotencyKey, request);
        if (result.replayed()) {
            return ResponseEntity.ok().header("Idempotent-Replayed", "true").body(result.order());
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create("/api/orders/" + result.order().id()))
                .header("Idempotent-Replayed", "false")
                .body(result.order());
    }

    @GetMapping("/api/orders")
    public Page<OrderSummaryDto> myOrders(@AuthenticationPrincipal Jwt jwt,
                                          @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
                                          Pageable pageable) {
        return service.myOrders(CurrentUser.id(jwt), pageable).map(OrderSummaryDto::from);
    }

    @GetMapping("/api/orders/{id}")
    public OrderDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.get(id, CurrentUser.id(jwt), CurrentUser.isAdmin(jwt));
    }

    @GetMapping("/api/admin/orders")
    @PreAuthorize("hasRole('ADMIN')")
    public Page<OrderSummaryDto> allOrders(@PageableDefault(size = 50, sort = "createdAt", direction = Sort.Direction.DESC)
                                           Pageable pageable) {
        return service.allOrders(pageable).map(OrderSummaryDto::from);
    }
}
