package com.example.kursach.api.service;

import java.util.Locale;

import static com.example.kursach.api.service.ServiceException.Reason.INVALID_INPUT;
import static com.example.kursach.api.service.ServiceException.Reason.PAYLOAD_TOO_LARGE;
import static com.example.kursach.api.service.ServiceException.Reason.UNSUPPORTED_MEDIA_TYPE;

final class ImageValidation {
    private static final int MAX_PHOTO_BYTES = 5 * 1024 * 1024;
    private static final String JPEG = "image/jpeg";
    private static final String PNG = "image/png";
    private static final String WEBP = "image/webp";

    private ImageValidation() { }

    static String validate(String contentType, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new ServiceException(INVALID_INPUT, "Выберите изображение");
        }
        if (bytes.length > MAX_PHOTO_BYTES) {
            throw new ServiceException(PAYLOAD_TOO_LARGE, "Фото должно быть меньше 5 МБ");
        }
        String normalizedType = "";
        if (contentType != null) {
            normalizedType = contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        }
        if (!JPEG.equals(normalizedType) && !PNG.equals(normalizedType) && !WEBP.equals(normalizedType)) {
            throw new ServiceException(UNSUPPORTED_MEDIA_TYPE, "Поддерживаются JPEG, PNG и WebP");
        }
        if (!hasMatchingImageSignature(bytes, normalizedType)) {
            throw new ServiceException(INVALID_INPUT, "Файл не является изображением выбранного типа");
        }
        return normalizedType;
    }

    private static boolean hasMatchingImageSignature(byte[] bytes, String contentType) {
        if (JPEG.equals(contentType)) {
            return bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        }
        if (PNG.equals(contentType)) {
            return bytes.length >= 8 && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        }
        if (WEBP.equals(contentType) && bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return true;
        }
        return false;
    }
}
