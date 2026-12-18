package com.restaurantwebsite.backend.service;

import com.restaurantwebsite.backend.dto.PosAddOrderItemRequest;
import com.restaurantwebsite.backend.dto.PosCreateOrderRequest;
import com.restaurantwebsite.backend.dto.PosCreateReservationRequest;
import com.restaurantwebsite.backend.entity.PickupOrder;
import com.restaurantwebsite.backend.entity.PosSyncStatus;
import com.restaurantwebsite.backend.entity.Reservation;
import com.restaurantwebsite.backend.repository.PickupOrderRepository;
import com.restaurantwebsite.backend.repository.ReservationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

// Delivers website pickup orders and reservations to the POS backend.
//
// Each record is saved first with posSyncStatus = PENDING, then pushed
// right away. If the POS backend is down or slow, the record stays PENDING
// and retryPending() tries again every minute — pos-backend recognises the
// externalRef ("web-order-42"), so a retry never creates a duplicate. After
// a day without success the record is marked FAILED and logged as an error.
@Service
@Slf4j
public class PosSyncService {

    static final Duration GIVE_UP_AFTER = Duration.ofHours(24);
    // Leaves the immediate push right after creation alone.
    private static final Duration RETRY_MIN_AGE = Duration.ofSeconds(30);

    private final PickupOrderRepository pickupOrderRepository;
    private final ReservationRepository reservationRepository;
    private final PosBackendClient posBackendClient;
    private final TransactionTemplate tx;

    public PosSyncService(PickupOrderRepository pickupOrderRepository,
                          ReservationRepository reservationRepository,
                          PosBackendClient posBackendClient,
                          PlatformTransactionManager transactionManager) {
        this.pickupOrderRepository = pickupOrderRepository;
        this.reservationRepository = reservationRepository;
        this.posBackendClient = posBackendClient;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void syncPickupOrder(Long id) {
        try {
            tx.executeWithoutResult(status -> pickupOrderRepository.findById(id).ifPresent(this::pushOrder));
        } catch (Exception e) {
            log.warn("Could not update POS sync state of pickup order {}: {}", id, e.getMessage());
        }
    }

    public void syncReservation(Long id) {
        try {
            tx.executeWithoutResult(status -> reservationRepository.findById(id).ifPresent(this::pushReservation));
        } catch (Exception e) {
            log.warn("Could not update POS sync state of reservation {}: {}", id, e.getMessage());
        }
    }

    @Scheduled(initialDelay = 30_000, fixedDelay = 60_000)
    public void retryPending() {
        LocalDateTime before = LocalDateTime.now().minus(RETRY_MIN_AGE);
        List<PickupOrder> orders = pickupOrderRepository.findByPosSyncStatusAndCreatedAtBefore(PosSyncStatus.PENDING, before);
        List<Reservation> reservations = reservationRepository.findByPosSyncStatusAndCreatedAtBefore(PosSyncStatus.PENDING, before);
        if (!orders.isEmpty() || !reservations.isEmpty()) {
            log.info("Retrying POS delivery of {} pickup order(s) and {} reservation(s)", orders.size(), reservations.size());
        }
        orders.forEach(o -> syncPickupOrder(o.getId()));
        reservations.forEach(r -> syncReservation(r.getId()));
    }

    private void pushOrder(PickupOrder order) {
        if (order.getPosSyncStatus() != PosSyncStatus.PENDING) {
            return;
        }
        try {
            List<PosAddOrderItemRequest> items = order.getItems().stream()
                    .map(i -> new PosAddOrderItemRequest(i.getItemNameSnapshot(), i.getUnitPriceSnapshot(), i.getQuantity()))
                    .toList();

            PosBackendClient.CreatedOrder created = posBackendClient.createOrder(new PosCreateOrderRequest(
                    "TAKEAWAY",
                    order.getCustomerName(),
                    order.getPickupTime() != null ? order.getPickupTime().toString() : null,
                    order.getPhone(),
                    order.getNotes(),
                    true,
                    "web-order-" + order.getId(),
                    items
            ));

            // A pos-backend that predates the "items" field creates an empty
            // order — add the items one by one in that case.
            if (created.itemCount() == 0) {
                for (PosAddOrderItemRequest item : items) {
                    posBackendClient.addOrderItem(created.id(), item);
                }
            }

            order.setPosSyncStatus(PosSyncStatus.SYNCED);
            order.setPosSyncError(null);
        } catch (Exception e) {
            markFailedAttempt(order.getId(), order.getCreatedAt(), e, "pickup order",
                    (status, error) -> { order.setPosSyncStatus(status); order.setPosSyncError(error); });
        }
    }

    private void pushReservation(Reservation reservation) {
        if (reservation.getPosSyncStatus() != PosSyncStatus.PENDING) {
            return;
        }
        try {
            posBackendClient.createReservation(new PosCreateReservationRequest(
                    reservation.getCustomerName(),
                    reservation.getPhone(),
                    reservation.getReservationDate(),
                    reservation.getReservationTime(),
                    reservation.getPartySize(),
                    reservation.getNotes(),
                    "web-res-" + reservation.getId()
            ));
            reservation.setPosSyncStatus(PosSyncStatus.SYNCED);
            reservation.setPosSyncError(null);
        } catch (Exception e) {
            markFailedAttempt(reservation.getId(), reservation.getCreatedAt(), e, "reservation",
                    (status, error) -> { reservation.setPosSyncStatus(status); reservation.setPosSyncError(error); });
        }
    }

    private interface SyncStateSetter {
        void set(PosSyncStatus status, String error);
    }

    private void markFailedAttempt(Long id, LocalDateTime createdAt, Exception e, String kind, SyncStateSetter setter) {
        String error = e.getClass().getSimpleName() + ": " + e.getMessage();
        if (error.length() > 500) {
            error = error.substring(0, 500);
        }
        boolean givingUp = createdAt != null && createdAt.isBefore(LocalDateTime.now().minus(GIVE_UP_AFTER));
        if (givingUp) {
            setter.set(PosSyncStatus.FAILED, error);
            log.error("Giving up delivering {} {} to the POS app after {}h: {}", kind, id, GIVE_UP_AFTER.toHours(), error);
        } else {
            setter.set(PosSyncStatus.PENDING, error);
            log.warn("Could not deliver {} {} to the POS app, will retry: {}", kind, id, error);
        }
    }
}
