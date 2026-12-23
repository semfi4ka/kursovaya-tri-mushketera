package com.example.kursach;

import android.app.Activity;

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

    private final Activity activity;
    private volatile boolean closed;

    ChatApiClient(Activity activity) {
        this.activity = activity;
    }

    // Запросы одного экрана выполняются по одному.
    private void startRequest(Runnable request) {
        new Thread(() -> {
            synchronized (this) {
                if (!closed) request.run();
            }
        }).start();
    }

    // Каждый экран указывает, что сделать с ответом сервера.
    interface ChatsLoaded {
        void show(List<ChatSummary> chats);
    }

    interface MessagesLoaded {
        void show(List<ChatMessage> messages);
    }

    interface ChatCreated {
        void open(long chatId);
    }

    interface RequestError {
        void show(String message);
    }

    // Интерфейс обновляем только в главном потоке, пока экран не уничтожен.
    private void onScreen(Runnable action) {
        activity.runOnUiThread(() -> {
            if (closed || activity.isFinishing() || activity.isDestroyed()) return;
            action.run();
        });
    }

    void close() {
        closed = true;
    }

    void list(String cookie, ChatsLoaded success, RequestError error) {
        startRequest(() -> {
            try {
                String response = request(CHATS_URL, "GET", cookie, null);
                JSONArray json = new JSONArray(response);
                List<ChatSummary> chats = new ArrayList<>();
                for (int i = 0; i < json.length(); i++) {
                    chats.add(new ChatSummary(json.getJSONObject(i)));
                }
                onScreen(() -> success.show(chats));
            } catch (IOException | JSONException e) {
                onScreen(() -> error.show(e.getMessage()));
            }
        });
    }

    void messages(long chatId, String cookie, MessagesLoaded success, RequestError error) {
        startRequest(() -> {
            try {
                String url = CHATS_URL + "/" + chatId + "/messages";
                String response = request(url, "GET", cookie, null);
                JSONArray json = new JSONArray(response);
                List<ChatMessage> history = new ArrayList<>();
                for (int i = 0; i < json.length(); i++) {
                    history.add(new ChatMessage(json.getJSONObject(i)));
                }
                onScreen(() -> success.show(history));
            } catch (IOException | JSONException e) {
                onScreen(() -> error.show(e.getMessage()));
            }
        });
    }

    void apply(long orderId, String text, String cookie, ChatCreated success, RequestError error) {
        startRequest(() -> {
            try {
                String url = AuthApiClient.BASE_URL + "/api/orders/" + orderId + "/applications";
                String response = postText(url, text, cookie);
                long chatId = new JSONObject(response).getLong("chatId");
                onScreen(() -> success.open(chatId));
            } catch (IOException | JSONException e) {
                onScreen(() -> error.show(e.getMessage()));
            }
        });
    }

    void send(long chatId, String text, String cookie, Runnable success, RequestError error) {
        startRequest(() -> {
            try {
                String url = CHATS_URL + "/" + chatId + "/messages";
                postText(url, text, cookie);
                onScreen(success);
            } catch (IOException | JSONException e) {
                onScreen(() -> error.show(e.getMessage()));
            }
        });
    }

    private static String postText(String url, String text, String cookie) throws JSONException, IOException {
        JSONObject body = new JSONObject();
        body.put("text", text);
        return request(url, "POST", cookie, body);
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
            if (status >= 200 && status < 300) {
                return readText(connection.getInputStream());
            }
            String message = "Не удалось выполнить запрос";
            InputStream stream = connection.getErrorStream();
            if (stream != null) {
                String response = readText(stream);
                if (!response.isEmpty()) {
                    message = new JSONObject(response).optString("message", message);
                }
            }
            throw new IOException(message);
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
