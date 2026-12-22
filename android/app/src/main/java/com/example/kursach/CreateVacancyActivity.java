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
    static final String EXTRA_EDIT_ID = "edit_vacancy_id";
    private static final int MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String sessionCookie;
    private String submissionId;
    private long editId;
    private boolean formLoaded;
    private boolean hasOriginalImage;
    private boolean removeOriginalImage;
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
        editId = getIntent().getLongExtra(EXTRA_EDIT_ID, 0);
        if (sessionCookie == null) {
            finish();
            return;
        }
        submissionId = savedInstanceState == null ? UUID.randomUUID().toString()
                : savedInstanceState.getString("submission_id");
        if (savedInstanceState != null && savedInstanceState.getString("image_uri") != null) {
            imageUri = Uri.parse(savedInstanceState.getString("image_uri"));
        }
        formLoaded = editId == 0 || (savedInstanceState != null && savedInstanceState.getBoolean("form_loaded"));
        if (savedInstanceState != null) {
            hasOriginalImage = savedInstanceState.getBoolean("original_image");
            removeOriginalImage = savedInstanceState.getBoolean("remove_original_image");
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
        if (editId > 0) {
            ((TextView) findViewById(R.id.vacancyHeading)).setText(R.string.vacancy_edit);
            ((TextView) findViewById(R.id.vacancyBack)).setText(R.string.vacancy_back_to_details);
        }
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.vacancyRoot), (view, insets) -> {
            Insets padding = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            view.setPadding(padding.left, padding.top, padding.right, padding.bottom);
            return insets;
        });
        ActivityResultLauncher<String> picker = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri == null) return;
            imageUri = uri;
            removeOriginalImage = false;
            updateImageControls();
        });
        findViewById(R.id.vacancyBack).setOnClickListener(v -> finish());
        chooseImage.setOnClickListener(v -> picker.launch("image/*"));
        removeImage.setOnClickListener(v -> {
            imageUri = null;
            removeOriginalImage = hasOriginalImage;
            updateImageControls();
        });
        publish.setOnClickListener(v -> publishVacancy());
        updateImageControls();
        setPublishing(false);
        if (!formLoaded) loadVacancy();
    }

    private void updateImageControls() {
        boolean hasImage = imageUri != null || (hasOriginalImage && !removeOriginalImage);
        chooseImage.setText(hasImage ? R.string.vacancy_replace_image : R.string.vacancy_choose_image);
        removeImage.setVisibility(hasImage ? View.VISIBLE : View.GONE);
    }

    private void loadVacancy() {
        status.setOnClickListener(null);
        status.setClickable(false);
        status.setText(R.string.order_loading);
        status.setVisibility(View.VISIBLE);
        executor.execute(() -> {
            try {
                Order order = OrderApiClient.getOwned(editId, sessionCookie);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    title.setText(order.title);
                    description.setText(order.description);
                    city.setText(order.city);
                    payout.setText(order.payout == null ? "" : order.payout.toString());
                    workMode.check(order.remote ? R.id.vacancyRemote : R.id.vacancyOnSite);
                    hasOriginalImage = order.hasImage;
                    formLoaded = true;
                    status.setVisibility(View.GONE);
                    updateImageControls();
                    setPublishing(false);
                });
            } catch (IOException | JSONException failure) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    String message = failure instanceof OrderApiClient.VacancyException ? failure.getMessage() : "";
                    status.setText(message == null || message.isEmpty() ? getString(R.string.order_load_failed) : message);
                    status.setOnClickListener(v -> loadVacancy());
                });
            }
        });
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
            if (editId == 0) request.put("submissionId", submissionId);
            request.put("title", vacancyTitle);
            request.put("description", vacancyDescription);
            request.put("city", city.getText().toString().trim());
            request.put("workMode", workMode.getCheckedRadioButtonId() == R.id.vacancyRemote ? "REMOTE" : "ON_SITE");
            if (amount != null) request.put("payout", amount);
        } catch (JSONException failure) {
            showFailure(getString(editId > 0 ? R.string.vacancy_save_failed : R.string.vacancy_publish_failed));
            return;
        }

        Uri selectedImage = imageUri;
        boolean removeCurrentImage = removeOriginalImage;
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
                if (editId > 0) {
                    OrderApiClient.update(editId, request, sessionCookie, image, imageType, removeCurrentImage);
                } else {
                    OrderApiClient.publish(request, sessionCookie, image, imageType);
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    setResult(RESULT_OK);
                    finish();
                });
            } catch (OrderApiClient.VacancyException failure) {
                String message = failure.getMessage();
                runOnUiThread(() -> showFailure(message == null || message.isEmpty()
                        ? getString(editId > 0 ? R.string.vacancy_save_failed : R.string.vacancy_publish_failed)
                        : message));
            } catch (IOException failure) {
                runOnUiThread(() -> showFailure(getString(editId > 0 ? R.string.vacancy_save_failed
                        : R.string.vacancy_publish_connection_failed)));
            }
        });
    }

    private byte[] readImage(Uri uri) throws OrderApiClient.VacancyException {
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IOException("Image is unavailable");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_IMAGE_BYTES) {
                    throw new OrderApiClient.VacancyException(getString(R.string.vacancy_image_size));
                }
                output.write(buffer, 0, count);
            }
            return output.toByteArray();
        } catch (OrderApiClient.VacancyException tooLarge) {
            throw tooLarge;
        } catch (IOException | SecurityException unavailable) {
            throw new OrderApiClient.VacancyException(getString(R.string.vacancy_image_unavailable));
        }
    }

    private void showFailure(String message) {
        if (isFinishing() || isDestroyed()) return;
        setPublishing(false);
        status.setText(message);
        status.setVisibility(View.VISIBLE);
    }

    private void setPublishing(boolean publishing) {
        boolean editable = formLoaded && !publishing;
        for (View field : new View[]{title, description, city, payout, chooseImage, removeImage, publish,
                findViewById(R.id.vacancyRemote), findViewById(R.id.vacancyOnSite)}) {
            field.setEnabled(editable);
        }
        publish.setText(editId > 0
                ? (publishing ? R.string.vacancy_saving : R.string.vacancy_save)
                : (publishing ? R.string.vacancy_publishing : R.string.vacancy_publish));
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString("submission_id", submissionId);
        outState.putBoolean("form_loaded", formLoaded);
        outState.putBoolean("original_image", hasOriginalImage);
        outState.putBoolean("remove_original_image", removeOriginalImage);
        if (imageUri != null) outState.putString("image_uri", imageUri.toString());
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
