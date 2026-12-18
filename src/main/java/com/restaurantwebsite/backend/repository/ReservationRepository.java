package com.restaurantwebsite.backend.repository;

import com.restaurantwebsite.backend.entity.Reservation;
import com.restaurantwebsite.backend.entity.PosSyncStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    List<Reservation> findAllByOrderByReservationDateAscReservationTimeAsc();
    List<Reservation> findByPosSyncStatusAndCreatedAtBefore(PosSyncStatus status, LocalDateTime before);
    long deleteByReservationDateBefore(LocalDate date);
}