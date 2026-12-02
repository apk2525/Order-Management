package com.furniture.orders.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.furniture.orders.domain.OrderItemStatus;
import com.furniture.orders.dto.*;
import com.furniture.orders.entity.Order;
import com.furniture.orders.entity.OrderItem;
import com.furniture.orders.entity.OutboxEvent;
import com.furniture.orders.exception.OrderNotFoundException;
import com.furniture.orders.repository.OrderItemRepository;
import com.furniture.orders.repository.OrderRepository;
import com.furniture.orders.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderCreationService {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ObjectMapper objectMapper;
    private final OutboxEventRepository outboxEventRepository;


    public List<Order> findAll() {
        return orderRepository.findAll();
    }

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest createOrderRequest) {
        OrderItem orderItem = new OrderItem();
        orderItem.setProductId(createOrderRequest.productId());
        orderItem.setQuantity(createOrderRequest.quantity());
        orderItem.setStatus(OrderItemStatus.CREATED);

        Order order = new Order(createOrderRequest.productId()
                ,createOrderRequest.quantity(),"CREATED");
        order.addItem(orderItem);
        Order savedOrder = orderRepository.save(order);

        String payload
        =serializeEvent(createOrderCreatedEvent(savedOrder));
        OutboxEvent outboxEvent = new OutboxEvent("ORDER_CREATED", savedOrder.getId(), payload);
        outboxEventRepository.save(outboxEvent);
/*/testing transactional rollback
        if (true) {
            throw new RuntimeException("Simulating transaction failure");
        }*/

        return new OrderResponse(savedOrder.getId()
                ,"Product" + savedOrder.getProductId()
                ,savedOrder.getQuantity()
                ,savedOrder.getStatus());
    }

    public List<OrderResponse> getOrderList() {
        List<Order> orders = orderRepository.findAll();
        return orders.stream()
                .map(order -> new OrderResponse(order.getId()
                        ,"Product"+ order.getProductId()
                        ,order.getQuantity()
                        ,order.getStatus()))
                .collect(Collectors.toList());
    }

    public OrderResponse getOrder(Long id) {
        Optional<Order> order = orderRepository.findById(id);
        return order.map(value -> new OrderResponse(value.getId()
                , "Product" + value.getProductId()
                , value.getQuantity()
                , value.getStatus())).orElseThrow(()->new OrderNotFoundException(id));
    }
@Transactional
    public OrderResponse updateOrderDetails(Long id,UpdateOrderRequest updateOrderRequest) {
        Order order = orderRepository.findById(id).orElseThrow(()->new OrderNotFoundException(id));
            order.setQuantity(updateOrderRequest.quantity());
            order.setProductId(updateOrderRequest.productId());
       //order =  orderRepository.save(order);
       return new OrderResponse(order.getId()
               ,"Product"+order.getProductId()
               ,order.getQuantity()
               ,order.getStatus());
    }

    public void deleteOrder(Long id) {
        orderRepository.findById(id).orElseThrow(()->new OrderNotFoundException(id));
        orderRepository.deleteById(id);
    }
    @Transactional
    public void updateQuantityWithLock(Long orderId,int newQuantity) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(()->new OrderNotFoundException(orderId));
        order.setQuantity(newQuantity);

    }

    public List<OrderResponse> getOrdersByStatus(String status) {
        return orderRepository.findOrdersByStatus(status)
                .stream()
                .map(order-> new OrderResponse(
                        order.getId()
                        ,"Product"+order.getProductId()
                        ,order.getQuantity()
                        ,order.getStatus()
                )).toList();
    }

    public Page<OrderResponse> getOrdersByStatusPaginated(
            String status,int page, int size) {
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by("id").ascending());

        Page<Order> orders =
                orderRepository.findByStatus(status,pageable);
        return orders.map(order -> new OrderResponse(
                order.getId(),
                "Product"+order.getProductId()
                ,order.getQuantity()
                ,order.getStatus()
        ));
    }

    public CursorPageResponse getOrdersByCursor(
            String status, Long lastSeenId, int size) {

        Pageable pageable = PageRequest.of(0, size + 1);

        List<Order> orders = orderRepository.findNextOrders(
                status, lastSeenId, pageable);

        boolean hasNext = orders.size() > size;

        List<OrderResponse> content = orders.stream()
                .limit(size)
                .map(order -> new OrderResponse(
                        order.getId(),
                        "Product" + order.getProductId(),
                        order.getQuantity(),
                        order.getStatus()
                ))
                .toList();

        Long nextCursor = hasNext && !content.isEmpty()
                ? content.get(content.size() - 1).id()
                : null;

        return new CursorPageResponse(content, nextCursor, hasNext);
    }

    private OrderCreatedEvent createOrderCreatedEvent(Order order) {
        List<OrderLineEvent> orderItems =
        order.getOrderItems()
                .stream()
                .map(orderItem ->
                        new OrderLineEvent(orderItem.getProductId(),orderItem.getQuantity()))
                .toList();
        return new OrderCreatedEvent(order.getId(), orderItems);
    }

    private String serializeEvent(OrderCreatedEvent orderCreatedEvent) {
        try {
            return objectMapper.writeValueAsString(orderCreatedEvent);
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize orderCreatedEvent", e);
        }

    }

    //n+1
    @Transactional(readOnly = true)
    public void getAllOrdersforNplusOne() {

        //List<Order> orders = orderRepository.findAllWithOrderItems(); --JOIN;FETCH
        //List<Order> orders = orderRepository.findAllBy();--EntityGraph

        List<Order> orders = orderRepository.findAll();
        for (Order order : orders) {
            System.out.println("Order ID: " + order.getId());

            for (OrderItem item : order.getOrderItems()) {
                System.out.println("Product ID: " + item.getProductId());
            }
        }
    }
}
