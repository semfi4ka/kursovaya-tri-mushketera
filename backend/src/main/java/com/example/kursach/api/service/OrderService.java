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
import static com.example.kursach.api.service.ServiceException.Reason.INVALID_INPUT;
import static com.example.kursach.api.service.ServiceException.Reason.NOT_FOUND;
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
        return list(filter, null);
    }

    public List<OrderResponseDto> listOwned(Long userId, OrderFilter filter) {
        requireEmployer(userId);
        return list(filter, userId);
    }

    private List<OrderResponseDto> list(OrderFilter filter, Long employerId) {
        return orders.findByFilters(filter.query(), filter.city(), filter.minPrice(), filter.maxPrice(),
                        filter.workMode(), employerId)
                .stream().map(OrderService::toResponse).toList();
    }

    public Optional<OrderResponseDto> findById(long id) {
        return orders.findByIdAndDeletedFalse(id).map(OrderService::toResponse);
    }

    public OrderResponseDto findOwned(long id, Long userId) {
        requireEmployer(userId);
        return orders.findByIdAndEmployer_IdAndDeletedFalse(id, userId).map(OrderService::toResponse)
                .orElseThrow(OrderService::vacancyNotFound);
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
            throw employerRequired();
        }

        if (request.submissionId() == null) {
            throw new ServiceException(INVALID_INPUT, "Не указан идентификатор публикации");
        }
        String submissionId = request.submissionId().toString();
        Optional<Order> existing = orders.findByEmployer_IdAndSubmissionId(userId, submissionId);
        if (existing.isPresent()) return existing.get().getId();

        String contentType = image == null ? null : ImageValidation.validate(imageType, image);
        Order vacancy = new Order(LocalDate.now(ZoneId.of("Europe/Minsk")), request.title().strip(),
                request.description().strip(), normalizedCity(request), request.workMode(), request.payout(),
                employer, submissionId);
        long id = orders.saveAndFlush(vacancy).getId();
        if (image != null) orders.updateImage(id, image, contentType);
        return id;
    }

    @Transactional
    public void update(long id, Long userId, CreateOrderRequestDto request, byte[] image, String imageType,
                       boolean removeImage) {
        Order vacancy = ownedForUpdate(id, userId);
        if (image != null && removeImage) {
            throw new ServiceException(INVALID_INPUT, "Выберите замену или удаление изображения");
        }
        String contentType = image == null ? null : ImageValidation.validate(imageType, image);
        vacancy.revise(request.title().strip(), request.description().strip(), normalizedCity(request),
                request.workMode(), request.payout());
        if (image != null) orders.updateImage(id, image, contentType);
        if (removeImage) orders.removeImage(id);
    }

    @Transactional
    public void delete(long id, Long userId) {
        ownedForUpdate(id, userId).markDeleted();
    }

    private Order ownedForUpdate(long id, Long userId) {
        requireEmployer(userId);
        return orders.findOwnedForUpdate(id, userId).orElseThrow(OrderService::vacancyNotFound);
    }

    private void requireEmployer(Long userId) {
        if (userId == null) throw signInRequired();
        if (users.findById(userId).orElseThrow(OrderService::signInRequired).getRole() != UserRole.EMPLOYER) {
            throw employerRequired();
        }
    }

    private static String normalizedCity(CreateOrderRequestDto request) {
        return request.city() == null || request.city().isBlank() ? null : request.city().strip();
    }

    private static ServiceException signInRequired() {
        return new ServiceException(UNAUTHORIZED, "Войдите как заказчик, чтобы управлять вакансиями");
    }

    private static ServiceException employerRequired() {
        return new ServiceException(FORBIDDEN, "Управлять вакансиями может только заказчик");
    }

    private static ServiceException vacancyNotFound() {
        return new ServiceException(NOT_FOUND, "Вакансия не найдена в ваших публикациях");
    }

    private static OrderResponseDto toResponse(Order order) {
        return new OrderResponseDto(order.getId(), order.getPublishedOn(), order.isNewOrder(), order.getTitle(),
                order.getDescription(), order.getCity(), order.getWorkMode().name(), order.getPayout(),
                order.getLatitude() == null ? null : order.getLatitude().doubleValue(),
                order.getLongitude() == null ? null : order.getLongitude().doubleValue(), order.hasImage(),
                order.hasEmployer());
    }
}
