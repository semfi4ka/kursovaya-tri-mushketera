package com.example.kursach.api.service;

import com.example.kursach.api.dto.OrderResponseDto;
import com.example.kursach.api.entity.Order;
import com.example.kursach.api.filter.OrderFilter;
import com.example.kursach.api.repository.OrderRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
public class OrderService {
    private final OrderRepository orders;

    public OrderService(OrderRepository orders) {
        this.orders = orders;
    }

    public List<OrderResponseDto> list(OrderFilter filter) {
        return orders.findByFilters(filter.query(), filter.city(), filter.minPrice(), filter.maxPrice(), filter.workMode())
                .stream().map(OrderService::toResponse).toList();
    }

    public Optional<OrderResponseDto> findById(long id) {
        return orders.findById(id).map(OrderService::toResponse);
    }

    public List<String> listCities() {
        return orders.findCities();
    }

    public Optional<byte[]> findImage(long id) {
        return orders.findOrderImage(id);
    }

    private static OrderResponseDto toResponse(Order order) {
        return new OrderResponseDto(order.getId(), order.getPublishedOn(), order.isNewOrder(), order.getTitle(),
                order.getDescription(), order.getCity(), order.getWorkMode().name(), order.getPayout(),
                order.getLatitude() == null ? null : order.getLatitude().doubleValue(),
                order.getLongitude() == null ? null : order.getLongitude().doubleValue(), order.hasImage());
    }
}
