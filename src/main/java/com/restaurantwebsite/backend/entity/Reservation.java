package com.restaurantwebsite.backend.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Entity
@Table(name = "reservations")
@Data
@NoArgsConstructor
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String customerName;

    @Column(nullable = false)
    private String phone;

    @Column(nullable = false)
    private LocalDate reservationDate;

    @Column(nullable = false)
    private LocalTime reservationTime;

    @Column(nullable = false)
    private int partySize;

    @Column(length = 1000)
    private String notes;

    @Column(updatable = false)
    private LocalDateTime createdAt;

    // Whether this record has reached the POS app. NULL for records created
    // before this column existed (those were already pushed once), PENDING
    // until the POS backend accepts it, then SYNCED — or FAILED if it still
    // could not be delivered after a day of retries.
    @Enumerated(EnumType.STRING)
    @Column(name = "pos_sync_status", length = 20)
    private PosSyncStatus posSyncStatus;

    @Column(name = "pos_sync_error", length = 500)
    private String posSyncError;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}