package com.example.kursach;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONException;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class OrderDetailsActivity extends AppCompatActivity {
    public static final String EXTRA_ID = "order_id";
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private TextView status;
    private View content;
    private View respondButton;
    private TextView actionHint;
    private String sessionCookie;
    private String role;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_details);
        sessionCookie = getIntent().getStringExtra(AuthApiClient.EXTRA_SESSION_COOKIE);
        role = getIntent().getStringExtra(AuthApiClient.EXTRA_ROLE);

        status = findViewById(R.id.orderDetailsStatus);
        content = findViewById(R.id.orderDetailsContent);
        respondButton = findViewById(R.id.respondButton);
        actionHint = findViewById(R.id.orderActionHint);
        findViewById(R.id.backButton).setOnClickListener(view -> finish());
        respondButton.setOnClickListener(view -> showApplyDialog());
        long id = getIntent().getLongExtra(EXTRA_ID, 0);
        if (id > 0) {
            loadOrder(id);
        } else {
            finish();
        }
    }

    private void loadOrder(long id) {
        status.setText(R.string.order_loading);
        status.setOnClickListener(null);
        status.setClickable(false);
        status.setFocusable(false);
        executor.execute(() -> {
            Order order;
            try {
                order = OrderApiClient.get(id);
            } catch (IOException | JSONException failure) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    status.setText(R.string.order_load_failed);
                    status.setOnClickListener(view -> loadOrder(id));
                    status.setFocusable(true);
                });
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                ((TextView) findViewById(R.id.orderDate)).setText(order.dateLabel(this));
                ((TextView) findViewById(R.id.orderTitle)).setText(order.title);
                ((TextView) findViewById(R.id.orderDescription)).setText(order.description);
                ((TextView) findViewById(R.id.orderPayout)).setText(order.payoutLabel(this));
                ((TextView) findViewById(R.id.orderCity)).setText(order.city == null
                        ? getString(R.string.order_no_city) : order.city);
                ((TextView) findViewById(R.id.orderWorkMode)).setText(order.workModeLabel(this));
                status.setVisibility(View.GONE);
                content.setVisibility(View.VISIBLE);
                boolean employerAccount = "EMPLOYER".equals(role);
                respondButton.setVisibility(order.hasEmployer && !employerAccount ? View.VISIBLE : View.GONE);
                if (employerAccount) {
                    actionHint.setText(R.string.order_employer_read_only);
                    actionHint.setVisibility(View.VISIBLE);
                } else if (!order.hasEmployer) {
                    actionHint.setText(R.string.order_no_employer);
                    actionHint.setVisibility(View.VISIBLE);
                } else {
                    actionHint.setVisibility(View.GONE);
                }
            });
        });
    }

    private void showApplyDialog() {
        if (sessionCookie == null || !"USER".equals(role)) {
            Toast.makeText(this, R.string.chat_apply_login, Toast.LENGTH_SHORT).show();
            return;
        }
        EditText message = new EditText(this);
        message.setHint(R.string.chat_apply_hint);
        message.setGravity(Gravity.TOP | Gravity.START);
        message.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        message.setMinLines(3);
        message.setMaxLines(6);
        message.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        message.setPadding(padding, padding, padding, padding);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.chat_apply_title)
                .setView(message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.chat_apply_send, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String text = message.getText().toString().trim();
                    if (text.isEmpty()) {
                        message.setError(getString(R.string.chat_message_required));
                        return;
                    }
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                    long orderId = getIntent().getLongExtra(EXTRA_ID, 0L);
                    executor.execute(() -> {
                        try {
                            long chatId = ChatApiClient.apply(orderId, text, sessionCookie);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                dialog.dismiss();
                                Intent intent = new Intent(this, ChatActivity.class);
                                intent.putExtra(ChatActivity.EXTRA_CHAT_ID, chatId);
                                intent.putExtra(ChatActivity.EXTRA_CHAT_PARTICIPANT, "Работодатель");
                                intent.putExtra(ChatActivity.EXTRA_CHAT_ORDER_TITLE,
                                        ((TextView) findViewById(R.id.orderTitle)).getText().toString());
                                intent.putExtra(ChatActivity.EXTRA_USER_ID,
                                        getIntent().getLongExtra("user_id", 0L));
                                intent.putExtra(AuthApiClient.EXTRA_SESSION_COOKIE, sessionCookie);
                                startActivity(intent);
                            });
                        } catch (IOException | JSONException failure) {
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                String error = failure.getMessage();
                                Toast.makeText(this, error == null || error.isEmpty()
                                        ? getString(R.string.chat_apply_failed) : error, Toast.LENGTH_LONG).show();
                            });
                        }
                    });
                }));
        dialog.show();
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
