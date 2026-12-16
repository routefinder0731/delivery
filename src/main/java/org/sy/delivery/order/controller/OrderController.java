package org.sy.delivery.order.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.sy.delivery.auth.jwt.AuthUser;
import org.sy.delivery.order.dto.OrderCreateRequest;
import org.sy.delivery.order.dto.OrderResponse;
import org.sy.delivery.order.service.OrderService;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse createOrder(@AuthenticationPrincipal AuthUser authUser,
                                     @Valid @RequestBody OrderCreateRequest request) {
        return orderService.create(authUser.userId(), request);
    }

    @GetMapping("/{orderId}")
    public OrderResponse getOrder(@AuthenticationPrincipal AuthUser authUser,
                                  @PathVariable Long orderId) {
        return orderService.getOrder(authUser.userId(), orderId);
    }

    @PostMapping("/{orderId}/cancel")
    public OrderResponse cancelOrder(@AuthenticationPrincipal AuthUser authUser,
                                     @PathVariable Long orderId) {
        return orderService.cancel(authUser.userId(), orderId);
    }
}
