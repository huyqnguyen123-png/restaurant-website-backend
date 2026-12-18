package com.restaurantwebsite.backend.controller;

import com.restaurantwebsite.backend.dto.CreatePickupOrderRequest;
import com.restaurantwebsite.backend.dto.PickupOrderResponse;
import com.restaurantwebsite.backend.service.PosSyncService;
import com.restaurantwebsite.backend.service.RateLimiter;
import com.restaurantwebsite.backend.service.PickupOrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/pickup-orders")
@RequiredArgsConstructor
public class PickupOrderController {

    private final PickupOrderService pickupOrderService;
    private final PosSyncService posSyncService;
    private final RateLimiter rateLimiter;

    @PostMapping
    public ResponseEntity<PickupOrderResponse> create(@Valid @RequestBody CreatePickupOrderRequest request,
                                                      HttpServletRequest httpRequest) {
        rateLimiter.check("pickup-order", httpRequest);
        PickupOrderResponse created = pickupOrderService.create(request);
        rateLimiter.record("pickup-order", httpRequest);
        // After the save is committed, so a POS failure never loses the
        // customer's order — PosSyncService retries it later.
        posSyncService.syncPickupOrder(created.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<PickupOrderResponse>> getAll() {
        return ResponseEntity.ok(pickupOrderService.getAll());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        pickupOrderService.delete(id);
        return ResponseEntity.noContent().build();
    }
}