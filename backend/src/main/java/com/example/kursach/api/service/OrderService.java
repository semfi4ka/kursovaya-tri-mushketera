package com.example.kursach.api.service;

import com.example.kursach.api.dto.CreateOrderRequestDto;
import com.example.kursach.api.dto.OrderImageDto;
import com.example.kursach.api.dto.OrderResponseDto;
import com.example.kursach.api.entity.Order;
import com.example.kursach.api.entity.User;
import com.example.kursach.api.entity.UserRole;
import com.example.kursach.api.filter.OrderFilter;
import com.example.kursach.api.repository.OrderRepository;
import com.example.kursach.api.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static com.example.kursach.api.service.ServiceException.Reason.FORBIDDEN;
import static com.example.kursach.api.service.ServiceException.Reason.UNAUTHORIZED;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final UserRepository users;

    public OrderService(OrderRepository orders, UserRepository users) {
        this.orders = orders;
        this.users = users;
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

    public Optional<OrderImageDto> findImage(long id) {
        return orders.findOrderImage(id).map(image -> new OrderImageDto(image.getImageBytes(), image.getContentType()));
    }

    @Transactional
    public long publish(Long userId, CreateOrderRequestDto request, byte[] image, String imageType) {
        if (userId == null) throw signInRequired();
        User employer = users.findByIdForPublication(userId).orElseThrow(OrderService::signInRequired);
        if (employer.getRole() != UserRole.EMPLOYER) {
            throw new ServiceException(FORBIDDEN, "Публиковать вакансии может только работодатель");
        }

        String submissionId = request.submissionId().toString();
        Optional<Order> existing = orders.findByEmployer_IdAndSubmissionId(userId, submissionId);
        if (existing.isPresent()) return existing.get().getId();

        String contentType = image == null ? null : ImageValidation.validate(imageType, image);
        String city = request.city() == null || request.city().isBlank() ? null : request.city().strip();
        Order vacancy = new Order(LocalDate.now(ZoneId.of("Europe/Minsk")), request.title().strip(),
                request.description().strip(), city, request.workMode(), request.payout(), employer, submissionId);
        long id = orders.saveAndFlush(vacancy).getId();
        if (image != null) orders.updateImage(id, image, contentType);
        return id;
    }

    private static ServiceException signInRequired() {
        return new ServiceException(UNAUTHORIZED, "Войдите как работодатель, чтобы опубликовать вакансию");
    }

    private static OrderResponseDto toResponse(Order order) {
        return new OrderResponseDto(order.getId(), order.getPublishedOn(), order.isNewOrder(), order.getTitle(),
                order.getDescription(), order.getCity(), order.getWorkMode().name(), order.getPayout(),
                order.getLatitude() == null ? null : order.getLatitude().doubleValue(),
                order.getLongitude() == null ? null : order.getLongitude().doubleValue(), order.hasImage(),
                order.hasEmployer());
    }
}
