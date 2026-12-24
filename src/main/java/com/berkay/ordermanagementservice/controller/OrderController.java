package com.berkay.ordermanagementservice.controller;

import com.berkay.ordermanagementservice.dto.OrderRequest;
import com.berkay.ordermanagementservice.dto.OrderResponse;
import com.berkay.ordermanagementservice.dto.PageResponse;
import com.berkay.ordermanagementservice.dto.StatusChangeResponse;
import com.berkay.ordermanagementservice.enums.OrderStatus;
import com.berkay.ordermanagementservice.service.OrderService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController
{
    private final OrderService orderService;

    public OrderController(OrderService orderService)
    {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> placeOrder(
            Principal principal,
            @RequestHeader(name = "Idempotency-Key", required = false)
            @Pattern(regexp = "[!-~]{1,100}", message = "must be 1 to 100 printable ASCII characters") String idempotencyKey,
            @Valid @RequestBody OrderRequest request)
    {
        OrderResponse order = orderService.placeOrder(principal.getName(), idempotencyKey, request.items());
        return ResponseEntity.created(URI.create("/api/orders/" + order.id())).body(order);
    }

    @GetMapping
    public PageResponse<OrderResponse> getMyOrders(Principal principal,
                                                   @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
                                                   @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size)
    {
        return orderService.getCustomerOrders(principal.getName(), page, size);
    }

    @GetMapping("/{id}")
    public OrderResponse getOrder(@PathVariable Long id, Principal principal)
    {
        return orderService.getCustomerOrder(id, principal.getName());
    }

    /** Customers see the history of their own orders, admins of any order. */
    @GetMapping("/{id}/history")
    public List<StatusChangeResponse> getHistory(@PathVariable Long id, Authentication user)
    {
        boolean admin = user.getAuthorities().stream().anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        return orderService.getHistory(id, user.getName(), admin);
    }

    @PutMapping("/{id}/cancel")
    public OrderResponse cancelOrder(@PathVariable Long id, Principal principal)
    {
        return orderService.cancelOrder(id, principal.getName());
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public OrderResponse updateStatus(@PathVariable Long id, @RequestParam OrderStatus status, Principal principal)
    {
        return orderService.updateOrderStatus(id, status, principal.getName());
    }

    @GetMapping("/admin/all")
    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<OrderResponse> getAllOrders(@RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
                                                    @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size)
    {
        return orderService.getAllOrders(page, size);
    }
}
