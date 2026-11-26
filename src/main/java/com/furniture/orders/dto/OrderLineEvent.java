package com.furniture.orders.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record OrderLineEvent(Long productId, int quantity) {
}
