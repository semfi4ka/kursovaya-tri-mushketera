package com.example.kursach;

import org.json.JSONException;
import org.json.JSONObject;

import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

final class AuthApiClient {
    // Gradle installs an ADB reverse mapping from device localhost to the local API port.
    static final String BASE_URL = "http://127.0.0.1:8080";
    static final String EXTRA_ROLE = "account_role";
    static final String EXTRA_SESSION_COOKIE = "session_cookie";

    private AuthApiClient() { }

    static Result postJson(String path, JSONObject payload) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(BASE_URL + path).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(15000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload.toString().getBytes(StandardCharsets.UTF_8));
            }

            int statusCode = connection.getResponseCode();
            InputStream responseStream;
            if (statusCode >= 200 && statusCode < 300) {
                responseStream = connection.getInputStream();
            } else {
                responseStream = connection.getErrorStream();
            }
            String responseBody = readBody(responseStream);
            JSONObject response;
            if (responseBody.isEmpty()) {
                response = new JSONObject();
            } else {
                response = new JSONObject(responseBody);
            }

            if (statusCode >= 200 && statusCode < 300) {
                String header = connection.getHeaderField("Set-Cookie");
                String cookie = "";
                if (header != null) {
                    cookie = header.split(";", 2)[0];
                }
                if (!cookie.startsWith("JSESSIONID=") || cookie.length() == "JSESSIONID=".length()) {
                    return Result.failure("Сервер не создал сессию. Проверьте запуск новой версии сервера.");
                }
                return Result.success(response.getLong("userId"), response.getString("role"), cookie);
            }
            String message = response.optString("message", "Не удалось выполнить запрос");
            return Result.failure(message);
        } catch (IOException | JSONException exception) {
            Log.e("AuthApiClient", "Request failed: " + path, exception);
            return Result.failure("Не удалось связаться с локальным сервером. Проверьте, что Docker запущен.");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static void logout(String cookie) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(BASE_URL + "/api/auth/logout").openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("Cookie", cookie);
            connection.getResponseCode();
        } catch (IOException failure) {
            Log.w("AuthApiClient", "Could not reach the server during logout");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static String readBody(InputStream stream) throws IOException {
        if (stream == null) return "";
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
        }
        return body.toString();
    }

    static final class Result {
        final boolean successful;
        final long userId;
        final String role;
        final String sessionCookie;
        final String message;

        private Result(boolean successful, long userId, String role, String sessionCookie, String message) {
            this.successful = successful;
            this.userId = userId;
            this.role = role;
            this.sessionCookie = sessionCookie;
            this.message = message;
        }

        static Result success(long userId, String role, String cookie) {
            return new Result(true, userId, role, cookie, "");
        }

        static Result failure(String message) {
            return new Result(false, 0L, "", "", message);
        }
    }
}
