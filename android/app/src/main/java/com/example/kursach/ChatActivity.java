package com.example.kursach;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.List;

public class ChatActivity extends AppCompatActivity {
    public static final String EXTRA_CHAT_ID = "chat_id";
    public static final String EXTRA_CHAT_PARTICIPANT = "chat_participant";
    public static final String EXTRA_CHAT_ORDER_TITLE = "chat_order_title";
    public static final String EXTRA_USER_ID = "chat_user_id";

    private final ChatApiClient api = new ChatApiClient(this);
    private long chatId;
    private long userId;
    private String sessionCookie;
    private LinearLayout messageList;
    private ScrollView messageScroll;
    private EditText messageInput;
    private TextView status;
    private TextView sendButton;
    private boolean messagesLoading;
    private boolean chatVisible;
    private final Runnable refresh = this::refreshMessages;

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

        TextView participant = findViewById(R.id.chatParticipant);
        TextView order = findViewById(R.id.chatOrderTitle);
        participant.setText(getIntent().getStringExtra(EXTRA_CHAT_PARTICIPANT));
        order.setText(getIntent().getStringExtra(EXTRA_CHAT_ORDER_TITLE));

        messageList = findViewById(R.id.chatMessageList);
        messageScroll = findViewById(R.id.chatMessageScroll);
        messageInput = findViewById(R.id.chatMessageInput);
        status = findViewById(R.id.chatStatus);
        sendButton = findViewById(R.id.chatSendButton);
        findViewById(R.id.chatBack).setOnClickListener(view -> finish());
        sendButton.setOnClickListener(view -> sendMessage());
        showStatus(getString(R.string.chat_loading));
    }

    private void refreshMessages() {
        if (!chatVisible) return;
        loadMessages();
        messageList.postDelayed(refresh, 5000);
    }

    private void loadMessages() {
        if (!chatVisible || messagesLoading || !sendButton.isEnabled()) return;
        messagesLoading = true;
        api.messages(chatId, sessionCookie, this::showMessages, error -> {
            messagesLoading = false;
            if (error == null || error.isEmpty()) error = getString(R.string.chat_load_failed);
            showStatus(error);
        });
    }

    private void showMessages(List<ChatApiClient.ChatMessage> messages) {
        messagesLoading = false;
        status.setVisibility(View.GONE);
        if (messages.isEmpty()) {
            messageList.removeAllViews();
            showStatus(getString(R.string.chat_empty));
            return;
        }

        // В этом чате сообщения только добавляются.
        if (messages.size() == messageList.getChildCount()) return;
        messageList.removeAllViews();
        for (ChatApiClient.ChatMessage message : messages) {
            addMessage(message);
        }
        messageScroll.post(() -> messageScroll.fullScroll(View.FOCUS_DOWN));
    }

    private void addMessage(ChatApiClient.ChatMessage message) {
        TextView bubble = (TextView) getLayoutInflater().inflate(R.layout.item_message, messageList, false);
        bubble.setText(message.text);
        if (message.senderId == userId) {
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) bubble.getLayoutParams();
            params.gravity = Gravity.END;
            bubble.setBackgroundResource(R.drawable.chat_bubble_mine);
        }
        messageList.addView(bubble);
    }

    private void sendMessage() {
        String text = messageInput.getText().toString().trim();
        if (text.isEmpty()) {
            messageInput.setError(getString(R.string.chat_message_required));
            return;
        }

        sendButton.setEnabled(false);
        status.setVisibility(View.GONE);
        api.send(chatId, text, sessionCookie, () -> {
            sendButton.setEnabled(true);
            if (messageInput.getText().toString().trim().equals(text)) {
                messageInput.setText("");
            }
            loadMessages();
        }, error -> {
            sendButton.setEnabled(true);
            if (error == null || error.isEmpty()) error = getString(R.string.chat_send_failed);
            showStatus(error);
        });
    }

    private void showStatus(String message) {
        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        chatVisible = true;
        refreshMessages();
    }

    @Override
    protected void onPause() {
        chatVisible = false;
        if (messageList != null) messageList.removeCallbacks(refresh);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        api.close();
        super.onDestroy();
    }
}
