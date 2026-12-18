package com.restaurantwebsite.backend.controller;

import com.restaurantwebsite.backend.dto.CreateReservationRequest;
import com.restaurantwebsite.backend.dto.ReservationResponse;
import com.restaurantwebsite.backend.service.PosSyncService;
import com.restaurantwebsite.backend.service.RateLimiter;
import com.restaurantwebsite.backend.service.ReservationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;
    private final PosSyncService posSyncService;
    private final RateLimiter rateLimiter;

    @PostMapping
    public ResponseEntity<ReservationResponse> create(@Valid @RequestBody CreateReservationRequest request,
                                                      HttpServletRequest httpRequest) {
        rateLimiter.check("reservation", httpRequest);
        ReservationResponse created = reservationService.create(request);
        rateLimiter.record("reservation", httpRequest);
        // After the save is committed, so a POS failure never loses the
        // customer's reservation — PosSyncService retries it later.
        posSyncService.syncReservation(created.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<ReservationResponse>> getAll() {
        return ResponseEntity.ok(reservationService.getAll());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        reservationService.delete(id);
        return ResponseEntity.noContent().build();
    }
}