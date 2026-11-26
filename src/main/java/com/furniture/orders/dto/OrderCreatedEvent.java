package com.furniture.orders.dto;

import java.util.List;

public record OrderCreatedEvent(Long orderId, List<OrderLineEvent> orderLines) {
}
