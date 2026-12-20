package com.example.kursach;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CreateVacancyActivity extends AppCompatActivity {
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String sessionCookie;
    private String submissionId;
    private Uri imageUri;
    private EditText title;
    private EditText description;
    private EditText city;
    private EditText payout;
    private RadioGroup workMode;
    private TextView chooseImage;
    private View removeImage;
    private TextView publish;
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sessionCookie = getIntent().getStringExtra(AuthApiClient.EXTRA_SESSION_COOKIE);
        if (sessionCookie == null) {
            finish();
            return;
        }
        submissionId = savedInstanceState == null ? UUID.randomUUID().toString()
                : savedInstanceState.getString("submission_id");
        if (savedInstanceState != null && savedInstanceState.getString("image_uri") != null) {
            imageUri = Uri.parse(savedInstanceState.getString("image_uri"));
        }

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_create_vacancy);
        title = findViewById(R.id.vacancyTitle);
        description = findViewById(R.id.vacancyDescription);
        city = findViewById(R.id.vacancyCity);
        payout = findViewById(R.id.vacancyPayout);
        workMode = findViewById(R.id.vacancyWorkMode);
        chooseImage = findViewById(R.id.vacancyChooseImage);
        removeImage = findViewById(R.id.vacancyRemoveImage);
        publish = findViewById(R.id.vacancyPublish);
        status = findViewById(R.id.vacancyStatus);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.vacancyRoot), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });
        ActivityResultLauncher<String> picker = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri == null) return;
            imageUri = uri;
            updateImageControls();
        });
        findViewById(R.id.vacancyBack).setOnClickListener(v -> finish());
        chooseImage.setOnClickListener(v -> picker.launch("image/*"));
        removeImage.setOnClickListener(v -> {
            imageUri = null;
            updateImageControls();
        });
        publish.setOnClickListener(v -> publishVacancy());
        updateImageControls();
    }

    private void updateImageControls() {
        chooseImage.setText(imageUri == null ? R.string.vacancy_choose_image : R.string.vacancy_replace_image);
        removeImage.setVisibility(imageUri == null ? View.GONE : View.VISIBLE);
    }

    private void publishVacancy() {
        String vacancyTitle = title.getText().toString().trim();
        String vacancyDescription = description.getText().toString().trim();
        if (vacancyTitle.isEmpty()) {
            title.setError(getString(R.string.vacancy_title_required));
            title.requestFocus();
            return;
        }
        if (vacancyDescription.isEmpty()) {
            description.setError(getString(R.string.vacancy_description_required));
            description.requestFocus();
            return;
        }
        Integer amount = null;
        String payoutText = payout.getText().toString().trim();
        if (!payoutText.isEmpty()) {
            try {
                amount = Integer.parseInt(payoutText);
                if (amount < 0) throw new NumberFormatException();
            } catch (NumberFormatException invalid) {
                payout.setError(getString(R.string.vacancy_payout_invalid));
                payout.requestFocus();
                return;
            }
        }
        JSONObject request = new JSONObject();
        try {
            request.put("submissionId", submissionId);
            request.put("title", vacancyTitle);
            request.put("description", vacancyDescription);
            request.put("city", city.getText().toString().trim());
            request.put("workMode", workMode.getCheckedRadioButtonId() == R.id.vacancyRemote ? "REMOTE" : "ON_SITE");
            if (amount != null) request.put("payout", amount);
        } catch (JSONException failure) {
            showFailure(getString(R.string.vacancy_publish_failed));
            return;
        }

        Uri selectedImage = imageUri;
        setPublishing(true);
        status.setVisibility(View.GONE);
        executor.execute(() -> {
            try {
                String imageType = selectedImage == null ? null : getContentResolver().getType(selectedImage);
                if (selectedImage != null && !"image/jpeg".equals(imageType)
                        && !"image/png".equals(imageType) && !"image/webp".equals(imageType)) {
                    runOnUiThread(() -> showFailure(getString(R.string.vacancy_image_format)));
                    return;
                }
                byte[] image = selectedImage == null ? null : readImage(selectedImage);
                OrderApiClient.publish(request, sessionCookie, image, imageType);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setResult(RESULT_OK);
                    finish();
                });
            } catch (OrderApiClient.PublicationException failure) {
                String message = failure.getMessage();
                runOnUiThread(() -> showFailure(message == null || message.isEmpty()
                        ? getString(R.string.vacancy_publish_failed) : message));
            } catch (IOException failure) {
                runOnUiThread(() -> showFailure(getString(R.string.vacancy_publish_connection_failed)));
            }
        });
    }

    private byte[] readImage(Uri uri) throws OrderApiClient.PublicationException {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Image is unavailable");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_IMAGE_BYTES) {
                    throw new OrderApiClient.PublicationException(getString(R.string.vacancy_image_size));
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } catch (OrderApiClient.PublicationException tooLarge) {
            throw tooLarge;
        } catch (IOException | SecurityException unavailable) {
            throw new OrderApiClient.PublicationException(getString(R.string.vacancy_image_unavailable));
        }
    }

    private void showFailure(String message) {
        if (isFinishing() || isDestroyed()) return;
        setPublishing(false);
        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    private void setPublishing(boolean publishing) {
        publish.setEnabled(!publishing);
        chooseImage.setEnabled(!publishing);
        removeImage.setEnabled(!publishing);
        publish.setText(publishing ? R.string.vacancy_publishing : R.string.vacancy_publish);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("submission_id", submissionId);
        if (imageUri != null) outState.putString("image_uri", imageUri.toString());
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
