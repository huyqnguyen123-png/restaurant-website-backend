package com.restaurantwebsite.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PosCreateReservationRequest {
    private String customerName;
    private String phone;
    private LocalDate reservationDate;
    private LocalTime reservationTime;
    private int partySize;
    private String notes;
    // Lets pos-backend recognise a retry and return the existing reservation.
    private String externalRef;
}