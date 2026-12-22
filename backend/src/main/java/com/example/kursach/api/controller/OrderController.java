package com.example.kursach.api.controller;

import com.example.kursach.api.dto.CreateOrderRequestDto;
import com.example.kursach.api.dto.CreatedOrderDto;
import com.example.kursach.api.dto.CreatedChatDto;
import com.example.kursach.api.dto.MessageRequestDto;
import com.example.kursach.api.dto.OrderResponseDto;
import com.example.kursach.api.entity.WorkMode;
import com.example.kursach.api.filter.OrderFilter;
import com.example.kursach.api.service.OrderService;
import com.example.kursach.api.service.ChatService;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orders;
    private final ChatService chats;

    public OrderController(OrderService orders, ChatService chats) {
        this.orders = orders;
        this.chats = chats;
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

    @GetMapping("/mine")
    public List<OrderResponseDto> mine(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId,
            @RequestParam(defaultValue = "") String query) {
        return orders.listOwned(userId, new OrderFilter(query, "", null, null, null));
    }

    @GetMapping("/mine/{id}")
    public OrderResponseDto getMine(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId,
            @PathVariable long id) {
        return orders.findOwned(id, userId);
    }

    @PutMapping(path = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Void> update(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId,
            @PathVariable long id,
            @Valid @RequestPart("vacancy") CreateOrderRequestDto vacancy,
            @RequestPart(value = "image", required = false) MultipartFile image,
            @RequestParam(defaultValue = "false") boolean removeImage) throws IOException {
        orders.update(id, userId, vacancy, image == null ? null : image.getBytes(),
                image == null ? null : image.getContentType(), removeImage);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId,
            @PathVariable long id) {
        orders.delete(id, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CreatedOrderDto> publish(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId,
            @Valid @RequestPart("vacancy") CreateOrderRequestDto vacancy,
            @RequestPart(value = "image", required = false) MultipartFile image) throws IOException {
        long id = orders.publish(userId, vacancy, image == null ? null : image.getBytes(),
                image == null ? null : image.getContentType());
        return ResponseEntity.created(URI.create("/api/orders/" + id)).body(new CreatedOrderDto(id));
    }

    @PostMapping("/{id}/applications")
    public CreatedChatDto apply(
            @SessionAttribute(name = AuthController.AUTHENTICATED_USER_ID, required = false) Long userId,
            @PathVariable long id,
            @Valid @RequestBody MessageRequestDto request) {
        return new CreatedChatDto(chats.apply(userId, id, request.text()));
    }

    @GetMapping("/cities")
    public List<String> cities() {
        return orders.listCities();
    }

    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> image(@PathVariable long id) {
        return orders.findImage(id)
                .map(image -> ResponseEntity.ok().contentType(MediaType.parseMediaType(image.contentType()))
                        .body(image.bytes()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
