package com.restaurantwebsite.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class PosCreateOrderRequest {
    private String orderType;
    private String customerName;
    // ISO local date-time, e.g. "2026-12-17T18:30"
    private String pickupTime;
    private String customerPhone;
    private String notes;
    // Tells the POS this order came from the website, so the app highlights
    // it until staff confirm it and notifies the devices.
    private Boolean fromWebsite;
}