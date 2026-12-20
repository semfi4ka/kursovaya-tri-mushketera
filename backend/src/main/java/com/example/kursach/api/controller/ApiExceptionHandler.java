package com.example.kursach.api.controller;

import com.example.kursach.api.dto.ApiErrorDto;
import com.example.kursach.api.service.ServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorDto> handleImageSize() {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(new ApiErrorDto("Размер изображения не должен превышать 5 МБ"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorDto> handleValidation(MethodArgumentNotValidException failure) {
        FieldError fieldError = failure.getBindingResult().getFieldError();
        String message = fieldError == null ? "Проверьте данные запроса" : fieldError.getDefaultMessage();
        return ResponseEntity.badRequest().body(new ApiErrorDto(message));
    }

    @ExceptionHandler(ServiceException.class)
    public ResponseEntity<ApiErrorDto> handle(ServiceException failure) {
        HttpStatus status = switch (failure.reason()) {
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case UNAUTHORIZED -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN -> HttpStatus.FORBIDDEN;
            case CONFLICT -> HttpStatus.CONFLICT;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case PAYLOAD_TOO_LARGE -> HttpStatus.PAYLOAD_TOO_LARGE;
            case UNSUPPORTED_MEDIA_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
        };
        return ResponseEntity.status(status).body(new ApiErrorDto(failure.getMessage()));
    }
}
