package com.example.kursach;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class OrderApiClient {
    private static final String ORDERS_URL = AuthApiClient.BASE_URL + "/api/orders";

    private OrderApiClient() { }

    static List<Order> list(String query, String city, int minPrice, int maxPrice, String mode)
            throws IOException, JSONException {
        Uri.Builder url = Uri.parse(ORDERS_URL).buildUpon();
        if (!query.isEmpty()) url.appendQueryParameter("query", query);
        if (!city.isEmpty()) url.appendQueryParameter("city", city);
        if (minPrice >= 0) url.appendQueryParameter("minPrice", String.valueOf(minPrice));
        if (maxPrice >= 0) url.appendQueryParameter("maxPrice", String.valueOf(maxPrice));
        if (mode != null) url.appendQueryParameter("workMode", mode);
        return readOrders(loadJson(url.toString()));
    }

    static List<Order> listOwned(String query, String sessionCookie) throws IOException, JSONException {
        String url = Uri.parse(ORDERS_URL + "/mine").buildUpon()
                .appendQueryParameter("query", query).build().toString();
        return readOrders(loadJson(url, sessionCookie));
    }

    private static List<Order> readOrders(String response) throws JSONException {
        JSONArray json = new JSONArray(response);
        List<Order> orders = new ArrayList<>(json.length());
        for (int i = 0; i < json.length(); i++) orders.add(new Order(json.getJSONObject(i)));
        return orders;
    }

    static Order get(long id) throws IOException, JSONException {
        return new Order(new JSONObject(loadJson(ORDERS_URL + "/" + id)));
    }

    static Order getOwned(long id, String sessionCookie) throws IOException, JSONException {
        return new Order(new JSONObject(loadJson(ORDERS_URL + "/mine/" + id, sessionCookie)));
    }

    static List<String> cities() throws IOException, JSONException {
        JSONArray json = new JSONArray(loadJson(ORDERS_URL + "/cities"));
        List<String> cities = new ArrayList<>(json.length());
        for (int i = 0; i < json.length(); i++) cities.add(json.getString(i));
        return cities;
    }

    static Bitmap loadImage(long id) throws IOException {
        HttpURLConnection connection = open(ORDERS_URL + "/" + id + "/image", "image/*");
        try (InputStream input = connection.getInputStream()) {
            return BitmapFactory.decodeStream(input);
        } finally {
            connection.disconnect();
        }
    }

    static void publish(JSONObject vacancy, String sessionCookie, byte[] image, String imageType)
            throws IOException {
        saveVacancy("POST", ORDERS_URL, HttpURLConnection.HTTP_CREATED, vacancy, sessionCookie, image, imageType);
    }

    static void update(long id, JSONObject vacancy, String sessionCookie, byte[] image, String imageType,
                       boolean removeImage) throws IOException {
        saveVacancy("PUT", ORDERS_URL + "/" + id + "?removeImage=" + removeImage,
                HttpURLConnection.HTTP_NO_CONTENT, vacancy, sessionCookie, image, imageType);
    }

    static void delete(long id, String sessionCookie) throws IOException {
        HttpURLConnection connection = open(ORDERS_URL + "/" + id, "application/json");
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("DELETE");
            connection.setRequestProperty("Cookie", sessionCookie);
            requireStatus(connection, HttpURLConnection.HTTP_NO_CONTENT);
        } finally {
            connection.disconnect();
        }
    }

    private static void saveVacancy(String method, String url, int expectedStatus, JSONObject vacancy,
                                    String sessionCookie, byte[] image, String imageType) throws IOException {
        String boundary = UUID.randomUUID().toString();
        HttpURLConnection connection = open(url, "application/json");
        try {
            connection.setRequestMethod(method);
            connection.setDoOutput(true);
            connection.setChunkedStreamingMode(8192);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Cookie", sessionCookie);
            connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            try (OutputStream output = connection.getOutputStream()) {
                write(output, "--" + boundary + "\r\n"
                        + "Content-Disposition: form-data; name=\"vacancy\"\r\n"
                        + "Content-Type: application/json; charset=utf-8\r\n\r\n"
                        + vacancy + "\r\n");
                if (image != null) {
                    write(output, "--" + boundary + "\r\n"
                            + "Content-Disposition: form-data; name=\"image\"; filename=\"vacancy-image\"\r\n"
                            + "Content-Type: " + imageType + "\r\n\r\n");
                    output.write(image);
                    write(output, "\r\n");
                }
                write(output, "--" + boundary + "--\r\n");
            }
            requireStatus(connection, expectedStatus);
        } finally {
            connection.disconnect();
        }
    }

    private static void requireStatus(HttpURLConnection connection, int expected) throws IOException {
        if (connection.getResponseCode() == expected) return;
        try (InputStream error = connection.getErrorStream()) {
            String message = error == null ? "" : new JSONObject(readText(error)).optString("message");
            throw new VacancyException(message);
        } catch (JSONException failure) {
            throw new VacancyException("");
        }
    }

    private static void write(OutputStream output, String value) throws IOException {
        output.write(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String loadJson(String url) throws IOException {
        return loadJson(url, null);
    }

    private static String loadJson(String url, String sessionCookie) throws IOException {
        HttpURLConnection connection = open(url, "application/json");
        try {
            if (sessionCookie != null) {
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("Cookie", sessionCookie);
                requireStatus(connection, HttpURLConnection.HTTP_OK);
            }
            try (InputStream input = connection.getInputStream()) {
                return readText(input);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String readText(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
        return output.toString(StandardCharsets.UTF_8.name());
    }

    static final class VacancyException extends IOException {
        VacancyException(String message) {
            super(message);
        }
    }

    private static HttpURLConnection open(String url, String accept) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(7000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("Accept", accept);
        return connection;
    }
}
