package com.hitesh.ordermanagementservice.client;

import com.hitesh.ordermanagementservice.config.OrderProperties;
import com.hitesh.ordermanagementservice.exception.InsufficientStockException;
import com.hitesh.ordermanagementservice.model.OrderItem;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
public class ProductCatalogClient {

    private final RestClient restClient;
    private final OrderProperties properties;

    public ProductCatalogClient(OrderProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder()
                .baseUrl(properties.getProductCatalog().getBaseUrl())
                .build();
    }

    /**
     * Reserves (deduct=true) or restores (deduct=false) catalog inventory.
     * Rolls back partial deductions and throws {@link InsufficientStockException} if any item lacks stock.
     */
    public boolean adjustStockForItems(List<OrderItem> items, boolean deduct) {
        List<OrderItem> adjusted = new ArrayList<>();
        boolean allSucceeded = true;

        for (OrderItem item : items) {
            if (item.getProductId() == null || !item.getProductId().trim().matches("^\\d+$")) {
                continue;
            }
            int delta = deduct ? -item.getQuantity() : item.getQuantity();
            try {
                restClient.post()
                        .uri("/api/v1/products/{id}/stock/adjust", item.getProductId().trim())
                        .header("X-Internal-Service-Secret", properties.getSecurity().getInternalServiceSecret())
                        .body(new StockAdjustmentBody(delta))
                        .retrieve()
                        .toBodilessEntity();
                adjusted.add(item);
                log.info("Adjusted catalog stock for productId={} by delta={}", item.getProductId(), delta);
            } catch (HttpClientErrorException.BadRequest | HttpClientErrorException.Conflict ex) {
                if (deduct) {
                    rollbackAdjustments(adjusted);
                    throw new InsufficientStockException(
                            "Insufficient stock for productId=" + item.getProductId() + ": " + ex.getResponseBodyAsString()
                    );
                }
                allSucceeded = false;
            } catch (Exception ex) {
                log.warn("Could not adjust stock in catalog for productId={} delta={}: {}",
                        item.getProductId(), delta, ex.getMessage());
                allSucceeded = false;
            }
        }
        return allSucceeded && !adjusted.isEmpty();
    }

    private void rollbackAdjustments(List<OrderItem> adjusted) {
        for (OrderItem item : adjusted) {
            try {
                restClient.post()
                        .uri("/api/v1/products/{id}/stock/adjust", item.getProductId().trim())
                        .header("X-Internal-Service-Secret", properties.getSecurity().getInternalServiceSecret())
                        .body(new StockAdjustmentBody(item.getQuantity()))
                        .retrieve()
                        .toBodilessEntity();
            } catch (Exception rollbackEx) {
                log.error("Failed to rollback stock for productId={}: {}",
                        item.getProductId(), rollbackEx.getMessage());
            }
        }
    }

    private record StockAdjustmentBody(int delta) {
    }
}
