package com.example.kursach;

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

final class ChatApiClient {
    private static final String CHATS_URL = AuthApiClient.BASE_URL + "/api/chats";

    private ChatApiClient() { }

    static List<ChatSummary> list(String cookie) throws IOException, JSONException {
        JSONArray json = new JSONArray(request(CHATS_URL, "GET", cookie, null));
        List<ChatSummary> chats = new ArrayList<>(json.length());
        for (int i = 0; i < json.length(); i++) chats.add(new ChatSummary(json.getJSONObject(i)));
        return chats;
    }

    static List<ChatMessage> messages(long chatId, String cookie) throws IOException, JSONException {
        JSONArray json = new JSONArray(request(CHATS_URL + "/" + chatId + "/messages", "GET", cookie, null));
        List<ChatMessage> messages = new ArrayList<>(json.length());
        for (int i = 0; i < json.length(); i++) messages.add(new ChatMessage(json.getJSONObject(i)));
        return messages;
    }

    static long apply(long orderId, String text, String cookie) throws IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("text", text);
        JSONObject response = new JSONObject(request(AuthApiClient.BASE_URL + "/api/orders/"
                + orderId + "/applications", "POST", cookie, body));
        return response.getLong("chatId");
    }

    static void send(long chatId, String text, String cookie) throws IOException, JSONException {
        JSONObject body = new JSONObject();
        body.put("text", text);
        request(CHATS_URL + "/" + chatId + "/messages", "POST", cookie, body);
    }

    private static String request(String url, String method, String cookie, JSONObject body)
            throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setRequestMethod(method);
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(10000);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Cookie", cookie);
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream output = connection.getOutputStream()) {
                    output.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
            }
            int status = connection.getResponseCode();
            InputStream responseStream = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String response = responseStream == null ? "" : readText(responseStream);
            if (status < 200 || status >= 300) {
                String message = "Не удалось выполнить запрос";
                if (!response.isEmpty()) message = new JSONObject(response).optString("message", message);
                throw new ChatRequestException(message);
            }
            return response;
        } finally {
            connection.disconnect();
        }
    }

    private static String readText(InputStream input) throws IOException {
        try (InputStream stream = input; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }

    static final class ChatRequestException extends IOException {
        ChatRequestException(String message) {
            super(message);
        }
    }

    static final class ChatSummary {
        final long id;
        final String orderTitle;
        final String participantName;
        final String lastMessage;
        final boolean unread;

        ChatSummary(JSONObject data) throws JSONException {
            id = data.getLong("id");
            orderTitle = data.getString("orderTitle");
            participantName = data.getString("participantName");
            lastMessage = data.optString("lastMessage", "");
            unread = data.optBoolean("unread");
        }
    }

    static final class ChatMessage {
        final long senderId;
        final String text;

        ChatMessage(JSONObject data) throws JSONException {
            senderId = data.getLong("senderId");
            text = data.getString("text");
        }
    }
}
