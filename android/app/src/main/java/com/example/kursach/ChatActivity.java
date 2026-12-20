package com.example.kursach;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONException;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChatActivity extends AppCompatActivity {
    public static final String EXTRA_CHAT_ID = "chat_id";
    public static final String EXTRA_CHAT_PARTICIPANT = "chat_participant";
    public static final String EXTRA_CHAT_ORDER_TITLE = "chat_order_title";
    public static final String EXTRA_USER_ID = "chat_user_id";

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private long chatId;
    private long userId;
    private String sessionCookie;
    private LinearLayout messageList;
    private ScrollView messageScroll;
    private EditText messageInput;
    private TextView status;
    private TextView sendButton;
    private boolean messagesLoading;
    private int displayedMessageCount = -1;
    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshMessages = new Runnable() {
        @Override
        public void run() {
            loadMessages(false);
            refreshHandler.postDelayed(this, 5000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);
        chatId = getIntent().getLongExtra(EXTRA_CHAT_ID, 0L);
        userId = getIntent().getLongExtra(EXTRA_USER_ID, 0L);
        sessionCookie = getIntent().getStringExtra(AuthApiClient.EXTRA_SESSION_COOKIE);
        if (chatId <= 0 || sessionCookie == null) {
            finish();
            return;
        }

        ((TextView) findViewById(R.id.chatParticipant)).setText(
                getIntent().getStringExtra(EXTRA_CHAT_PARTICIPANT));
        ((TextView) findViewById(R.id.chatOrderTitle)).setText(
                getIntent().getStringExtra(EXTRA_CHAT_ORDER_TITLE));
        messageList = findViewById(R.id.chatMessageList);
        messageScroll = findViewById(R.id.chatMessageScroll);
        messageInput = findViewById(R.id.chatMessageInput);
        status = findViewById(R.id.chatStatus);
        sendButton = findViewById(R.id.chatSendButton);
        findViewById(R.id.chatBack).setOnClickListener(view -> finish());
        sendButton.setOnClickListener(view -> sendMessage());
        loadMessages(true);
    }

    private void loadMessages(boolean showLoading) {
        if (messagesLoading) return;
        messagesLoading = true;
        if (showLoading) {
            status.setText(R.string.chat_loading);
            status.setVisibility(View.VISIBLE);
        }
        executor.execute(() -> {
            List<ChatApiClient.ChatMessage> messages;
            try {
                messages = ChatApiClient.messages(chatId, sessionCookie);
            } catch (IOException | JSONException failure) {
                runOnUiThread(() -> {
                    messagesLoading = false;
                    showStatus(failure.getMessage() == null
                            ? getString(R.string.chat_load_failed) : failure.getMessage());
                });
                return;
            }
            runOnUiThread(() -> {
                messagesLoading = false;
                if (isFinishing() || isDestroyed()) return;
                if (displayedMessageCount != messages.size()) {
                    messageList.removeAllViews();
                    for (ChatApiClient.ChatMessage message : messages) addMessage(message);
                    displayedMessageCount = messages.size();
                    messageScroll.post(() -> messageScroll.fullScroll(View.FOCUS_DOWN));
                }
                status.setVisibility(messages.isEmpty() ? View.VISIBLE : View.GONE);
                if (messages.isEmpty()) status.setText(R.string.chat_empty);
            });
        });
    }

    private void addMessage(ChatApiClient.ChatMessage message) {
        TextView bubble = new TextView(this);
        bubble.setText(message.text);
        bubble.setTextColor(getColor(R.color.nav_active));
        bubble.setTextSize(16);
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10));
        boolean mine = message.senderId == userId;
        bubble.setBackgroundResource(mine ? R.drawable.chat_bubble_mine : R.drawable.chat_bubble_other);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.gravity = mine ? Gravity.END : Gravity.START;
        params.setMargins(dp(10), dp(4), dp(10), dp(4));
        messageList.addView(bubble, params);
    }

    private void sendMessage() {
        String text = messageInput.getText().toString().trim();
        if (text.isEmpty()) {
            messageInput.setError(getString(R.string.chat_message_required));
            return;
        }
        sendButton.setEnabled(false);
        status.setVisibility(View.GONE);
        executor.execute(() -> {
            try {
                ChatApiClient.send(chatId, text, sessionCookie);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    messageInput.setText("");
                    sendButton.setEnabled(true);
                    loadMessages(true);
                });
            } catch (IOException | JSONException failure) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    sendButton.setEnabled(true);
                    showStatus(failure.getMessage() == null
                            ? getString(R.string.chat_send_failed) : failure.getMessage());
                });
            }
        });
    }

    private void showStatus(String message) {
        if (isFinishing() || isDestroyed()) return;
        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshHandler.removeCallbacks(refreshMessages);
        refreshHandler.postDelayed(refreshMessages, 5000);
    }

    @Override
    protected void onPause() {
        refreshHandler.removeCallbacks(refreshMessages);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        refreshHandler.removeCallbacks(refreshMessages);
        executor.shutdownNow();
        super.onDestroy();
    }
}
