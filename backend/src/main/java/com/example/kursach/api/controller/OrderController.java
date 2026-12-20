package com.example.kursach.api.controller;

import com.example.kursach.api.dto.OrderResponseDto;
import com.example.kursach.api.entity.WorkMode;
import com.example.kursach.api.filter.OrderFilter;
import com.example.kursach.api.service.OrderService;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @GetMapping
    public List<OrderResponseDto> list(@RequestParam(defaultValue = "") String query,
                                    @RequestParam(defaultValue = "") String city,
                                    @RequestParam(required = false) Integer minPrice,
                                    @RequestParam(required = false) Integer maxPrice,
                                    @RequestParam(required = false) WorkMode workMode) {
        OrderFilter filter = new OrderFilter(query, city, minPrice, maxPrice, workMode);
        if (!filter.hasValidPriceRange()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Некорректный диапазон выплат");
        }
        return orders.list(filter);
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderResponseDto> get(@PathVariable long id) {
        return ResponseEntity.of(orders.findById(id));
    }

    @GetMapping("/cities")
    public List<String> cities() {
        return orders.listCities();
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable long id) {
        return orders.findImage(id)
                .map(bytes -> ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
