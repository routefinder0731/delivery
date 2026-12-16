package org.sy.delivery.order.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.sy.delivery.auth.jwt.AuthUser;
import org.sy.delivery.order.dto.OrderResponse;
import org.sy.delivery.order.dto.OrderStatusChangeRequest;
import org.sy.delivery.order.service.OrderService;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/owner/orders")
public class OwnerOrderController {

    private final OrderService orderService;

    @PatchMapping("/{orderId}/status")
    public OrderResponse changeStatus(@AuthenticationPrincipal AuthUser authUser,
                                      @PathVariable Long orderId,
                                      @Valid @RequestBody OrderStatusChangeRequest request) {
        return orderService.changeStatus(authUser.userId(), orderId, request.status());
    }
}
