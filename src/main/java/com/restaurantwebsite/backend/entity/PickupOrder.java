package com.restaurantwebsite.backend.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "pickup_orders")
@Data
@NoArgsConstructor
public class PickupOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String customerName;

    @Column(nullable = false)
    private String phone;

    @Column(length = 1000)
    private String notes;

    @Column(nullable = false)
    private LocalDateTime pickupTime;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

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

    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    @OneToMany(mappedBy = "pickupOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PickupOrderItem> items = new ArrayList<>();

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}