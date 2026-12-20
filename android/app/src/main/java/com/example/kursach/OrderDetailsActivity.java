package com.example.kursach;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_details);

        status = findViewById(R.id.orderDetailsStatus);
        content = findViewById(R.id.orderDetailsContent);
        respondButton = findViewById(R.id.respondButton);
        findViewById(R.id.backButton).setOnClickListener(view -> finish());
        respondButton.setOnClickListener(view ->
                Toast.makeText(this, "Отклик будет доступен в следующих этапах", Toast.LENGTH_SHORT).show());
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
                respondButton.setVisibility(View.VISIBLE);
            });
        });
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
