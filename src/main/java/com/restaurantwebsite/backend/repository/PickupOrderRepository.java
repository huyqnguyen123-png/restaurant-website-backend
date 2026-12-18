package com.restaurantwebsite.backend.repository;

import com.restaurantwebsite.backend.entity.PickupOrder;
import com.restaurantwebsite.backend.entity.PosSyncStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface PickupOrderRepository extends JpaRepository<PickupOrder, Long> {
    List<PickupOrder> findByPosSyncStatusAndCreatedAtBefore(PosSyncStatus status, LocalDateTime before);
}