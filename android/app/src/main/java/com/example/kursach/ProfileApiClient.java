package com.example.kursach;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class ProfileApiClient {
    private static final int CONNECT_TIMEOUT_MS = 7000;
    private static final int READ_TIMEOUT_MS = 20000;

    private ProfileApiClient() { }

    static JSONObject loadProfile(long userId) throws IOException, JSONException {
        HttpURLConnection connection = open(profilePath(userId), "GET");
        try {
            int statusCode = connection.getResponseCode();
            InputStream responseStream;
            if (statusCode >= 200 && statusCode < 300) {
                responseStream = connection.getInputStream();
            } else {
                responseStream = connection.getErrorStream();
            }
            String body = readText(responseStream);
            if (statusCode < 200 || statusCode >= 300) {
                throw new IOException(errorMessage(body, "Не удалось загрузить анкету"));
            }
            return new JSONObject(body);
        } finally {
            connection.disconnect();
        }
    }

    static void saveProfile(long userId, JSONObject profile) throws IOException {
        HttpURLConnection connection = open(profilePath(userId), "PUT");
        try {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(profile.toString().getBytes(StandardCharsets.UTF_8));
            }
            requireSuccess(connection, "Не удалось сохранить анкету");
        } finally {
            connection.disconnect();
        }
    }

    static void savePhoto(long userId, byte[] photoBytes) throws IOException {
        HttpURLConnection connection = open(profilePath(userId) + "/photo", "PUT");
        try {
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "image/jpeg");
            connection.setRequestProperty("Accept", "application/json");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(photoBytes);
            }
            requireSuccess(connection, "Не удалось сохранить фото");
        } finally {
            connection.disconnect();
        }
    }

    static byte[] loadPhoto(long userId) throws IOException {
        HttpURLConnection connection = open(profilePath(userId) + "/photo", "GET");
        try {
            int statusCode = connection.getResponseCode();
            if (statusCode == HttpURLConnection.HTTP_NOT_FOUND) return null;
            if (statusCode < 200 || statusCode >= 300) {
                String body = readText(connection.getErrorStream());
                throw new IOException(errorMessage(body, "Не удалось загрузить фото"));
            }
            return readBytes(connection.getInputStream());
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String path, String method) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(AuthApiClient.BASE_URL + path)
                .openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setRequestProperty("Accept", "application/json");
        return connection;
    }

    private static String profilePath(long userId) {
        return "/api/users/" + userId + "/profile";
    }

    private static void requireSuccess(HttpURLConnection connection, String fallback)
            throws IOException {
        int statusCode = connection.getResponseCode();
        if (statusCode < 200 || statusCode >= 300) {
            throw new IOException(errorMessage(readText(connection.getErrorStream()), fallback));
        }
    }

    private static String errorMessage(String body, String fallback) {
        if (body == null || body.isEmpty()) return fallback;
        try {
            return new JSONObject(body).optString("message", fallback);
        } catch (JSONException ignored) {
            return fallback;
        }
    }

    private static String readText(InputStream input) throws IOException {
        if (input == null) return "";
        return new String(readBytes(input), StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(InputStream input) throws IOException {
        if (input == null) return new byte[0];
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }
}
