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
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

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
        JSONArray json = new JSONArray(loadJson(url.toString()));
        List<Order> orders = new ArrayList<>(json.length());
        for (int i = 0; i < json.length(); i++) orders.add(new Order(json.getJSONObject(i)));
        return orders;
    }

    static Order get(long id) throws IOException, JSONException {
        return new Order(new JSONObject(loadJson(ORDERS_URL + "/" + id)));
    }

    static List<String> cities() throws IOException, JSONException {
        JSONArray json = new JSONArray(loadJson(ORDERS_URL + "/cities"));
        List<String> cities = new ArrayList<>(json.length());
        for (int i = 0; i < json.length(); i++) cities.add(json.getString(i));
        return cities;
    }

    static Bitmap loadImage(long id) throws IOException {
        HttpURLConnection connection = open(ORDERS_URL + "/" + id + "/image", "image/png");
        try (InputStream input = connection.getInputStream()) {
            return BitmapFactory.decodeStream(input);
        } finally {
            connection.disconnect();
        }
    }

    private static String loadJson(String url) throws IOException {
        HttpURLConnection connection = open(url, "application/json");
        try (InputStream input = connection.getInputStream()) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        } finally {
            connection.disconnect();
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
