package com.restaurantwebsite.backend.service;

import com.restaurantwebsite.backend.dto.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class PosBackendClient {

    private final RestClient restClient;

    public PosBackendClient(
            @Value("${pos.backend.url}") String posBackendUrl,
            @Value("${POS_API_KEY:}") String posApiKey) {
        // Timeouts so a hanging POS backend can't block a customer's request
        // or the retry job forever.
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(15));
        RestClient.Builder builder = RestClient.builder()
                .baseUrl(posBackendUrl)
                .requestFactory(requestFactory);
        // pos-backend rejects requests without this header once its own
        // POS_API_KEY is set — both services must use the same value.
        if (!posApiKey.isBlank()) {
            builder.defaultHeader("X-API-Key", posApiKey);
        }
        this.restClient = builder.build();
    }

    public List<PosMenuItemDto> getAllMenuItems() {
        PosMenuItemDto[] items = restClient.get()
                .uri("/menu-items")
                .retrieve()
                .body(PosMenuItemDto[].class);
        return items != null ? List.of(items) : List.of();
    }

    public record CreatedOrder(Long id, int itemCount) {}

    // Creates the order (with its items, on a pos-backend that supports it)
    // and returns its id and how many items it now has.
    public CreatedOrder createOrder(PosCreateOrderRequest request) {
        Map<?, ?> response = restClient.post()
                .uri("/orders")
                .body(request)
                .retrieve()
                .body(Map.class);
        if (response == null || response.get("id") == null) {
            throw new IllegalStateException("POS backend returned no order id");
        }
        Object items = response.get("items");
        int itemCount = items instanceof List<?> list ? list.size() : 0;
        return new CreatedOrder(Long.valueOf(response.get("id").toString()), itemCount);
    }

    public void addOrderItem(Long orderId, PosAddOrderItemRequest request) {
        restClient.post()
                .uri("/orders/{orderId}/items", orderId)
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }

    public void createReservation(PosCreateReservationRequest request) {
        restClient.post()
                .uri("/reservations")
                .body(request)
                .retrieve()
                .toBodilessEntity();
    }
}