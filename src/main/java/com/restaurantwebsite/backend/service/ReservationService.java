package com.restaurantwebsite.backend.service;

import com.restaurantwebsite.backend.dto.CreateReservationRequest;
import com.restaurantwebsite.backend.dto.ReservationResponse;
import com.restaurantwebsite.backend.entity.PosSyncStatus;
import com.restaurantwebsite.backend.entity.Reservation;
import com.restaurantwebsite.backend.exception.ResourceNotFoundException;
import com.restaurantwebsite.backend.repository.ReservationRepository;
import com.restaurantwebsite.backend.util.BusinessHours;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationService {

    private final ReservationRepository reservationRepository;

    public ReservationResponse create(CreateReservationRequest request) {
        if (!BusinessHours.isValidReservationTime(request.getReservationDate(), request.getReservationTime())) {
            throw new IllegalArgumentException(
                    "Selected date/time is outside our reservation hours. Please choose a valid time slot.");
        }

        Reservation reservation = new Reservation();
        reservation.setCustomerName(request.getCustomerName());
        reservation.setPhone(request.getPhone());
        reservation.setReservationDate(request.getReservationDate());
        reservation.setReservationTime(request.getReservationTime());
        reservation.setPartySize(request.getPartySize());
        reservation.setNotes(request.getNotes());
        // Delivered to the POS app right after saving (see
        // ReservationController), and retried by PosSyncService until it
        // gets through.
        reservation.setPosSyncStatus(PosSyncStatus.PENDING);

        Reservation saved = reservationRepository.save(reservation);
        return toResponse(saved);
    }

    // The website keeps its own copy of each reservation only until it has
    // been handed to the POS app. Once the reservation day has passed it's
    // no longer needed here, so it is deleted (DSGVO: no longer than
    // necessary). Runs every hour, so it also catches up after a restart.
    @Scheduled(cron = "0 10 * * * *")
    @Transactional
    public void deletePastReservations() {
        long deleted = reservationRepository.deleteByReservationDateBefore(LocalDate.now());
        if (deleted > 0) {
            log.info("Deleted {} past reservation(s)", deleted);
        }
    }

    public List<ReservationResponse> getAll() {
        return reservationRepository.findAllByOrderByReservationDateAscReservationTimeAsc().stream()
                .map(this::toResponse)
                .toList();
    }

    public void delete(Long id) {
        Reservation reservation = reservationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Reservation not found with id: " + id));
        reservationRepository.delete(reservation);
    }

    private ReservationResponse toResponse(Reservation r) {
        return new ReservationResponse(
                r.getId(),
                r.getCustomerName(),
                r.getPhone(),
                r.getReservationDate(),
                r.getReservationTime(),
                r.getPartySize(),
                r.getNotes(),
                r.getCreatedAt(),
                r.getPosSyncStatus() != null ? r.getPosSyncStatus().name() : null
        );
    }
}