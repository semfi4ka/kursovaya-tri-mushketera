package com.example.kursach;

import android.os.Bundle;
import android.content.Intent;
import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewStub;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.Typeface;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import java.util.Locale;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONException;
import org.json.JSONObject;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.maplibre.android.MapLibre;

public class MainActivity extends AppCompatActivity {
    private static final String[] CITIES = {"Любой город", "Минск", "Витебск", "Гомель", "Брест"};
    private static final String ACTIVE_PAGE = "active_page";
    private static final String MAP_OPEN = "map_open";
    private static final String MAP_VIEW_STATE = "map_view_state";
    private EditText searchInput;
    private LinearLayout orderCards;
    private View emptyState;
    private View mapContent;
    private OrderMapView orderMap;
    private TextView mapHint;
    private TextView mapSummary;
    private boolean mapMode;
    private String selectedCity = "";
    private int minPrice;
    private int maxPrice;
    private boolean remoteOnly;
    private boolean onSiteOnly;
    private int activePage;
    private long userId;
    private JSONObject loadedProfile;
    private Bitmap profileBitmap;
    private boolean profileLoading;
    private boolean profileLoaded;
    private boolean clientNotesExpanded;
    private ImageView profilePhotoView;
    private ImageButton profilePhotoButton;
    private final ExecutorService profileExecutor = Executors.newSingleThreadExecutor();
    private ActivityResultLauncher<String> photoPicker;
    private final OnBackPressedCallback pageBackCallback = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            showPage(R.id.navOrders);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        userId = savedInstanceState == null
                ? getIntent().getLongExtra("user_id", 0L)
                : savedInstanceState.getLong("profile_user_id", getIntent().getLongExtra("user_id", 0L));
        photoPicker = registerForActivityResult(new ActivityResultContracts.GetContent(), this::onPhotoSelected);
        searchInput = findViewById(R.id.searchInput);
        getOnBackPressedDispatcher().addCallback(this, pageBackCallback);
        findViewById(R.id.navOrders).setOnClickListener(v -> showPage(R.id.navOrders));
        findViewById(R.id.navChats).setOnClickListener(v -> showPage(R.id.navChats));
        findViewById(R.id.navBalance).setOnClickListener(v -> showPage(R.id.navBalance));
        findViewById(R.id.navProfile).setOnClickListener(v -> showPage(R.id.navProfile));
        findViewById(R.id.navSupport).setOnClickListener(v -> showPage(R.id.navSupport));
        bindProfileActions();
        findViewById(R.id.supportHelp).setOnClickListener(v ->
                new HelpSheet().showNow(getSupportFragmentManager(), "support_help"));
        findViewById(R.id.supportAbout).setOnClickListener(v ->
                startActivity(new Intent(this, AboutActivity.class)));
        showPage(savedInstanceState == null ? R.id.navOrders
                : savedInstanceState.getInt(ACTIVE_PAGE, R.id.navOrders));
        orderCards = findViewById(R.id.orderCards);
        emptyState = findViewById(R.id.emptyState);
        mapContent = findViewById(R.id.mapContent);
        mapHint = findViewById(R.id.mapHint);
        mapSummary = findViewById(R.id.mapSummary);
        findViewById(R.id.listTab).setOnClickListener(v -> setMapMode(false));
        findViewById(R.id.mapTab).setOnClickListener(v -> setMapMode(true));
        for (int i = 0; i < orderCards.getChildCount(); i++) {
            final int orderIndex = i;
            View card = orderCards.getChildAt(i);
            card.setOnClickListener(v -> openOrderDetails(orderIndex));
        }
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilters();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        findViewById(R.id.filterButton).setOnClickListener(v -> showFilters());
        boolean restoreMap = savedInstanceState != null && savedInstanceState.getBoolean(MAP_OPEN);
        if (restoreMap) prepareMap(savedInstanceState.getBundle(MAP_VIEW_STATE));
        setMapMode(restoreMap);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(ACTIVE_PAGE, activePage);
        outState.putLong("profile_user_id", userId);
        outState.putBoolean(MAP_OPEN, mapMode);
        if (orderMap != null) {
            Bundle mapState = new Bundle();
            orderMap.onSaveInstanceState(mapState);
            outState.putBundle(MAP_VIEW_STATE, mapState);
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (orderMap != null) orderMap.onLowMemory();
    }

    private void prepareMap(Bundle mapState) {
        if (orderMap != null) return;
        MapLibre.getInstance(this);
        ViewStub stub = findViewById(R.id.orderMapStub);
        orderMap = (OrderMapView) stub.inflate();
        orderMap.onCreate(mapState);
        getLifecycle().addObserver(orderMap);
        View mapUnavailable = findViewById(R.id.mapUnavailable);
        mapUnavailable.setOnClickListener(view -> orderMap.loadMap());
        findViewById(R.id.mapOverview).setOnClickListener(view -> orderMap.resetCamera());
        findViewById(R.id.mapZoomIn).setOnClickListener(view -> orderMap.zoomBy(1));
        findViewById(R.id.mapZoomOut).setOnClickListener(view -> orderMap.zoomBy(-1));
        orderMap.showOrders(this::openOrderDetails, failed ->
                mapUnavailable.setVisibility(failed ? View.VISIBLE : View.GONE), mapState != null);
    }

    private void showPage(int pageId) {
        boolean showOrders = pageId == R.id.navOrders;
        if (!showOrders && searchInput.hasFocus()) {
            WindowCompat.getInsetsController(getWindow(), searchInput)
                    .hide(WindowInsetsCompat.Type.ime());
            searchInput.clearFocus();
        }
        findViewById(R.id.orderFeed).setVisibility(showOrders ? View.VISIBLE : View.GONE);
        findViewById(R.id.chatsPage).setVisibility(pageId == R.id.navChats ? View.VISIBLE : View.GONE);
        findViewById(R.id.balancePage).setVisibility(pageId == R.id.navBalance ? View.VISIBLE : View.GONE);
        findViewById(R.id.profilePage).setVisibility(pageId == R.id.navProfile ? View.VISIBLE : View.GONE);
        findViewById(R.id.supportPage).setVisibility(pageId == R.id.navSupport ? View.VISIBLE : View.GONE);
        activePage = pageId;
        setActiveNavigation(pageId);
        pageBackCallback.setEnabled(!showOrders);
        if (pageId == R.id.navProfile) showProfile();
    }

    private void bindProfileActions() {
        profilePhotoView = findViewById(R.id.profilePhoto);
        profilePhotoButton = findViewById(R.id.profilePhotoButton);
        profilePhotoButton.setOnClickListener(v -> {
            if (userId <= 0L) {
                Toast.makeText(this, "Войдите в аккаунт, чтобы добавить фото", Toast.LENGTH_SHORT).show();
                return;
            }
            photoPicker.launch("image/*");
        });
        findViewById(R.id.profileGuestLogin).setOnClickListener(v -> openLoginFromProfile());
        findViewById(R.id.profileIntroAction).setOnClickListener(v -> showProfileEditor());
        findViewById(R.id.profileEditName).setOnClickListener(v -> showProfileEditor());
        findViewById(R.id.profileEditAbout).setOnClickListener(v -> showProfileEditor());
        findViewById(R.id.profileEditClientNotes).setOnClickListener(v -> showProfileEditor());
        findViewById(R.id.profileStatistics).setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("Моя статистика")
                        .setMessage("Оценки и отзывы появятся после первых выполненных заказов.")
                        .setPositiveButton("Понятно", null)
                        .show());
        findViewById(R.id.profileShare).setOnClickListener(v -> shareProfile());
        findViewById(R.id.profileSettings).setOnClickListener(v -> showProfileSettings());
        findViewById(R.id.profileClientNotesHeader).setOnClickListener(v -> toggleClientNotes());
    }

    private void showProfile() {
        boolean signedIn = userId > 0L;
        findViewById(R.id.profileGuestState).setVisibility(signedIn ? View.GONE : View.VISIBLE);
        findViewById(R.id.profileSections).setVisibility(signedIn ? View.VISIBLE : View.GONE);
        if (signedIn && !profileLoaded && !profileLoading) loadProfile();
    }

    private void loadProfile() {
        profileLoading = true;
        ((TextView) findViewById(R.id.profileFullName)).setText("Загрузка анкеты…");
        profileExecutor.execute(() -> {
            JSONObject profile = null;
            Bitmap photo = null;
            Exception failure = null;
            try {
                profile = ProfileApiClient.loadProfile(userId);
                if (profile.optBoolean("hasPhoto")) {
                    try {
                        byte[] imageBytes = ProfileApiClient.loadPhoto(userId);
                        if (imageBytes != null) {
                            photo = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.length);
                        }
                    } catch (IOException ignored) {
                        // Keep the profile details available even if its photo cannot be fetched.
                    }
                }
            } catch (IOException | JSONException exception) {
                failure = exception;
            }
            JSONObject resultProfile = profile;
            Bitmap resultPhoto = photo;
            Exception resultFailure = failure;
            runOnUiThread(() -> {
                profileLoading = false;
                if (isFinishing()) return;
                if (resultFailure != null || resultProfile == null) {
                    profileLoaded = false;
                    ((TextView) findViewById(R.id.profileFullName)).setText("Не удалось загрузить анкету");
                    Toast.makeText(this, "Проверьте подключение к локальному серверу и откройте анкету ещё раз",
                            Toast.LENGTH_LONG).show();
                    return;
                }
                loadedProfile = resultProfile;
                profileBitmap = resultPhoto;
                profileLoaded = true;
                renderProfile();
            });
        });
    }

    private void renderProfile() {
        if (loadedProfile == null) return;
        String surname = profileText("surname").trim();
        String firstName = profileText("firstName").trim();
        String patronymic = profileText("patronymic").trim();
        String fullName = joinName(surname, firstName, patronymic);
        ((TextView) findViewById(R.id.profileFullName)).setText(fullName);
        ((TextView) findViewById(R.id.profileUsername))
                .setText("@" + loadedProfile.optString("username", ""));
        ((TextView) findViewById(R.id.profileBirthDate))
                .setText("Дата рождения · " + formatBirthDate(loadedProfile.optString("birthDate", "")));
        ((TextView) findViewById(R.id.profilePhone))
                .setText("Телефон · " + loadedProfile.optString("phone", ""));
        ((TextView) findViewById(R.id.profileEmail))
                .setText("Почта · " + loadedProfile.optString("email", ""));

        String about = profileText("about").trim();
        ((TextView) findViewById(R.id.profileAboutText)).setText(about.isEmpty()
                ? "Добавьте пару слов о себе, своих навыках и желаемой подработке."
                : about);
        String clientNotes = profileText("clientNotes").trim();
        ((TextView) findViewById(R.id.profileClientNotesText)).setText(clientNotes.isEmpty()
                ? "Напишите, что поможет заказчику подготовиться к работе с вами."
                : clientNotes);
        ((TextView) findViewById(R.id.profileEditClientNotes)).setText(clientNotes.isEmpty()
                ? "Добавить информацию" : "Изменить информацию");

        if (profileBitmap != null) {
            profilePhotoView.setImageTintList(null);
            profilePhotoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
            profilePhotoView.setImageBitmap(profileBitmap);
        } else {
            profilePhotoView.setImageResource(R.drawable.ic_nav_profile);
            profilePhotoView.setImageTintList(android.content.res.ColorStateList.valueOf(0xFF9A9AA1));
            profilePhotoView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        }

        boolean needsProfileDetails = !loadedProfile.optBoolean("hasPhoto") || about.isEmpty();
        findViewById(R.id.profileIntroCard).setVisibility(needsProfileDetails ? View.VISIBLE : View.GONE);
        TextView introTitle = findViewById(R.id.profileIntroTitle);
        TextView introText = findViewById(R.id.profileIntroText);
        TextView introAction = findViewById(R.id.profileIntroAction);
        if (!loadedProfile.optBoolean("hasPhoto")) {
            introTitle.setText("Добавьте фото и расскажите о себе");
            introText.setText("Заказчикам будет проще узнать вас и выбрать для подработки.");
            introAction.setText("Заполнить анкету");
        } else {
            introTitle.setText("Расскажите о себе");
            introText.setText("Добавьте навыки и укажите, какую подработку вы ищете.");
            introAction.setText("Добавить информацию");
        }
    }

    private String joinName(String surname, String firstName, String patronymic) {
        StringBuilder name = new StringBuilder();
        if (!surname.isEmpty()) name.append(surname);
        if (!firstName.isEmpty()) {
            if (name.length() > 0) name.append(' ');
            name.append(firstName);
        }
        if (!patronymic.isEmpty()) {
            if (name.length() > 0) name.append(' ');
            name.append(patronymic);
        }
        return name.toString();
    }

    private String profileText(String key) {
        if (loadedProfile == null || loadedProfile.isNull(key)) return "";
        return loadedProfile.optString(key, "");
    }

    private String formatBirthDate(String value) {
        if (value == null || value.length() < 10) return "Не указана";
        return value.substring(8, 10) + "." + value.substring(5, 7) + "." + value.substring(0, 4);
    }

    private void toggleClientNotes() {
        clientNotesExpanded = !clientNotesExpanded;
        findViewById(R.id.profileClientNotesBody)
                .setVisibility(clientNotesExpanded ? View.VISIBLE : View.GONE);
        ((TextView) findViewById(R.id.profileClientNotesToggle))
                .setText(clientNotesExpanded ? "−" : "＋");
        findViewById(R.id.profileClientNotesHeader).setContentDescription(
                clientNotesExpanded ? "Свернуть информацию для заказчика" : "Развернуть информацию для заказчика");
    }

    private void showProfileSettings() {
        if (userId <= 0L) {
            openLoginFromProfile();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Настройки анкеты")
                .setItems(new String[]{"Редактировать анкету", "Выйти из аккаунта"}, (dialog, index) -> {
                    if (index == 0) showProfileEditor();
                    else openLoginFromProfile();
                })
                .show();
    }

    private void openLoginFromProfile() {
        startActivity(new Intent(this, AuthActivity.class));
        finish();
    }

    private void shareProfile() {
        if (loadedProfile == null) return;
        String fullName = joinName(loadedProfile.optString("surname", ""),
                loadedProfile.optString("firstName", ""), loadedProfile.optString("patronymic", ""));
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, fullName + " — анкета исполнителя в приложении «Подработка»");
        startActivity(Intent.createChooser(share, "Поделиться анкетой"));
    }

    private void showProfileEditor() {
        if (userId <= 0L) {
            openLoginFromProfile();
            return;
        }
        if (!profileLoaded || loadedProfile == null) {
            Toast.makeText(this, "Сначала дождитесь загрузки анкеты", Toast.LENGTH_SHORT).show();
            return;
        }

        View editor = LayoutInflater.from(this).inflate(R.layout.dialog_profile_edit, null, false);
        EditText surname = editor.findViewById(R.id.profileEditSurname);
        EditText firstName = editor.findViewById(R.id.profileEditFirstName);
        EditText patronymic = editor.findViewById(R.id.profileEditPatronymic);
        EditText about = editor.findViewById(R.id.profileEditAbout);
        EditText clientNotes = editor.findViewById(R.id.profileEditClientNotes);
        surname.setText(profileText("surname"));
        firstName.setText(profileText("firstName"));
        patronymic.setText(profileText("patronymic"));
        about.setText(profileText("about"));
        clientNotes.setText(profileText("clientNotes"));

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Редактировать анкету")
                .setView(editor)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String surnameValue = surname.getText().toString().trim();
            String firstNameValue = firstName.getText().toString().trim();
            if (surnameValue.isEmpty()) {
                surname.setError("Введите фамилию");
                surname.requestFocus();
                return;
            }
            if (firstNameValue.isEmpty()) {
                firstName.setError("Введите имя");
                firstName.requestFocus();
                return;
            }
            JSONObject update = new JSONObject();
            try {
                update.put("surname", surnameValue);
                update.put("firstName", firstNameValue);
                update.put("patronymic", patronymic.getText().toString().trim());
                update.put("about", about.getText().toString().trim());
                update.put("clientNotes", clientNotes.getText().toString().trim());
            } catch (JSONException exception) {
                Toast.makeText(this, "Не удалось подготовить изменения", Toast.LENGTH_SHORT).show();
                return;
            }

            button.setEnabled(false);
            profileExecutor.execute(() -> {
                Exception failure = null;
                try {
                    ProfileApiClient.saveProfile(userId, update);
                } catch (IOException exception) {
                    failure = exception;
                }
                Exception resultFailure = failure;
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    button.setEnabled(true);
                    if (resultFailure != null) {
                        Toast.makeText(this, resultFailure.getMessage() == null
                                ? "Не удалось сохранить анкету" : resultFailure.getMessage(), Toast.LENGTH_LONG).show();
                        return;
                    }
                    loadedProfile = updateProfileJson(loadedProfile, update);
                    renderProfile();
                    dialog.dismiss();
                    Toast.makeText(this, "Анкета сохранена", Toast.LENGTH_SHORT).show();
                });
            });
        }));
        dialog.show();
    }

    private JSONObject updateProfileJson(JSONObject profile, JSONObject update) {
        try {
            profile.put("surname", update.getString("surname"));
            profile.put("firstName", update.getString("firstName"));
            profile.put("patronymic", update.getString("patronymic"));
            profile.put("about", update.getString("about"));
            profile.put("clientNotes", update.getString("clientNotes"));
        } catch (JSONException ignored) { }
        return profile;
    }

    private void onPhotoSelected(Uri uri) {
        if (uri == null) return;
        profilePhotoButton.setEnabled(false);
        profilePhotoButton.setAlpha(0.6f);
        profileExecutor.execute(() -> {
            Exception failure = null;
            byte[] photoBytes = null;
            Bitmap newPhoto = null;
            try {
                photoBytes = readProfilePhoto(uri);
                ProfileApiClient.savePhoto(userId, photoBytes);
                newPhoto = BitmapFactory.decodeByteArray(photoBytes, 0, photoBytes.length);
            } catch (IOException exception) {
                failure = exception;
            }
            byte[] resultBytes = photoBytes;
            Bitmap resultPhoto = newPhoto;
            Exception resultFailure = failure;
            runOnUiThread(() -> {
                profilePhotoButton.setEnabled(true);
                profilePhotoButton.setAlpha(1f);
                if (isFinishing()) return;
                if (resultFailure != null || resultPhoto == null) {
                    String message = resultFailure == null ? "Не удалось обработать это изображение"
                            : (resultFailure.getMessage() == null ? "Не удалось сохранить фото" : resultFailure.getMessage());
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                    return;
                }
                profileBitmap = resultPhoto;
                profilePhotoView.setImageTintList(null);
                profilePhotoView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                profilePhotoView.setImageBitmap(profileBitmap);
                try {
                    loadedProfile.put("hasPhoto", resultBytes != null && resultBytes.length > 0);
                } catch (JSONException ignored) { }
                renderProfile();
                Toast.makeText(this, "Фото сохранено в анкете", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private byte[] readProfilePhoto(Uri uri) throws IOException {
        ContentResolver resolver = getContentResolver();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) throw new IOException("Не удалось открыть выбранное фото");
            BitmapFactory.decodeStream(input, null, bounds);
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Выберите изображение в формате JPEG, PNG или WebP");
        }
        int sampleSize = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sampleSize > 1440) sampleSize *= 2;
        BitmapFactory.Options decodeOptions = new BitmapFactory.Options();
        decodeOptions.inSampleSize = sampleSize;
        Bitmap bitmap;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) throw new IOException("Не удалось открыть выбранное фото");
            bitmap = BitmapFactory.decodeStream(input, null, decodeOptions);
        }
        if (bitmap == null) throw new IOException("Не удалось обработать это изображение");

        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input != null) orientation = new ExifInterface(input)
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        }
        Matrix transform = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: transform.setScale(-1f, 1f); break;
            case ExifInterface.ORIENTATION_ROTATE_180: transform.setRotate(180f); break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                transform.setRotate(180f);
                transform.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                transform.setRotate(90f);
                transform.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90: transform.setRotate(90f); break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                transform.setRotate(-90f);
                transform.postScale(-1f, 1f);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270: transform.setRotate(-90f); break;
            default: break;
        }
        if (!transform.isIdentity()) {
            Bitmap oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), transform, true);
            if (oriented != bitmap) bitmap.recycle();
            bitmap = oriented;
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int quality = 86;
        do {
            output.reset();
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output);
            quality -= 8;
        } while (output.size() > 5 * 1024 * 1024 && quality >= 62);
        bitmap.recycle();
        if (output.size() > 5 * 1024 * 1024) {
            throw new IOException("Фото слишком большое. Выберите другое изображение");
        }
        return output.toByteArray();
    }

    private void setActiveNavigation(int activeItemId) {
        int[] itemIds = {R.id.navOrders, R.id.navChats, R.id.navBalance, R.id.navProfile, R.id.navSupport};
        for (int itemId : itemIds) {
            LinearLayout item = findViewById(itemId);
            boolean selected = itemId == activeItemId;
            item.setSelected(selected);
            item.getChildAt(0).setSelected(selected);
            item.getChildAt(1).setSelected(selected);
        }
    }

    private void setMapMode(boolean showMap) {
        mapMode = showMap;
        orderCards.setVisibility(showMap ? View.GONE : View.VISIBLE);
        findViewById(R.id.orderCategories).setVisibility(showMap ? View.GONE : View.VISIBLE);
        mapContent.setVisibility(showMap ? View.VISIBLE : View.GONE);
        if (showMap) prepareMap(null);
        TextView listTab = findViewById(R.id.listTab);
        TextView mapTab = findViewById(R.id.mapTab);
        listTab.setBackgroundResource(showMap
                ? R.drawable.segmented_unselected : R.drawable.segmented_selected);
        mapTab.setBackgroundResource(showMap
                ? R.drawable.segmented_selected : R.drawable.segmented_unselected);
        listTab.setTextColor(getColor(showMap ? R.color.nav_inactive : R.color.nav_active));
        mapTab.setTextColor(getColor(showMap ? R.color.nav_active : R.color.nav_inactive));
        listTab.setTypeface(null, showMap ? Typeface.NORMAL : Typeface.BOLD);
        mapTab.setTypeface(null, showMap ? Typeface.BOLD : Typeface.NORMAL);
        applyFilters();
    }

    private void openOrderDetails(int orderIndex) {
        View card = orderCards.getChildAt(orderIndex);
        if (!(card instanceof LinearLayout) || card.getVisibility() != View.VISIBLE) return;
        LinearLayout cardContent = (LinearLayout) card;
        String date = ((TextView) cardContent.getChildAt(0)).getText().toString();
        String title = ((TextView) cardContent.getChildAt(1)).getText().toString();
        String description = ((TextView) cardContent.getChildAt(2)).getText().toString();
        String tag = String.valueOf(card.getTag()).toLowerCase(Locale.ROOT);
        Matcher priceMatcher = Pattern.compile("\\d+").matcher(tag);
        String payout = priceMatcher.find() ? priceMatcher.group() + " Br" : "Не указана";
        String city = "Город не указан";
        for (int i = 1; i < CITIES.length; i++) {
            if (tag.contains(CITIES[i].toLowerCase(Locale.ROOT))) {
                city = CITIES[i];
                break;
            }
        }
        String workMode = tag.contains("дистанц") || tag.contains("удалён")
                || tag.contains("удаленно") ? "Дистанционно" : "На месте";
        Intent intent = new Intent(this, OrderDetailsActivity.class);
        intent.putExtra(OrderDetailsActivity.EXTRA_DATE, date);
        intent.putExtra(OrderDetailsActivity.EXTRA_TITLE, title);
        intent.putExtra(OrderDetailsActivity.EXTRA_DESCRIPTION, description);
        intent.putExtra(OrderDetailsActivity.EXTRA_CITY, city);
        intent.putExtra(OrderDetailsActivity.EXTRA_PAYOUT, payout);
        intent.putExtra(OrderDetailsActivity.EXTRA_WORK_MODE, workMode);
        startActivity(intent);
    }

    private void showFilters() {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_filters, null);
        Spinner citySpinner = content.findViewById(R.id.citySpinner);
        CheckBox remoteCheckBox = content.findViewById(R.id.remoteCheckBox);
        CheckBox onSiteCheckBox = content.findViewById(R.id.onSiteCheckBox);
        EditText minPriceInput = content.findViewById(R.id.minPriceInput);
        EditText maxPriceInput = content.findViewById(R.id.maxPriceInput);

        ArrayAdapter<String> citiesAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, CITIES);
        citiesAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        citySpinner.setAdapter(citiesAdapter);
        for (int i = 0; i < CITIES.length; i++) {
            if (CITIES[i].equalsIgnoreCase(selectedCity) || (selectedCity.isEmpty() && i == 0)) {
                citySpinner.setSelection(i);
                break;
            }
        }
        remoteCheckBox.setChecked(remoteOnly);
        onSiteCheckBox.setChecked(onSiteOnly);
        if (minPrice > 0) minPriceInput.setText(String.valueOf(minPrice));
        if (maxPrice > 0) maxPriceInput.setText(String.valueOf(maxPrice));

        androidx.appcompat.app.AlertDialog dialog = new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Фильтры")
                .setView(content)
                .setPositiveButton("Применить", null)
                .setNeutralButton("Сбросить", null)
                .setNegativeButton("Отмена", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawableResource(R.drawable.dialog_rounded_background);
            }
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String minText = minPriceInput.getText().toString().trim();
                String maxText = maxPriceInput.getText().toString().trim();
                int newMin = parsePrice(minText);
                int newMax = parsePrice(maxText);
                if (newMin < 0 || newMax < 0) {
                    Toast.makeText(this, "Введите корректную цену", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (newMin > 0 && newMax > 0 && newMin > newMax) {
                    Toast.makeText(this, "Цена «От» не может быть больше цены «До»", Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedCity = citySpinner.getSelectedItemPosition() == 0
                        ? "" : CITIES[citySpinner.getSelectedItemPosition()].toLowerCase(Locale.ROOT);
                remoteOnly = remoteCheckBox.isChecked();
                onSiteOnly = onSiteCheckBox.isChecked();
                minPrice = newMin;
                maxPrice = newMax;
                applyFilters();
                dialog.dismiss();
            });
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                selectedCity = "";
                minPrice = 0;
                maxPrice = 0;
                remoteOnly = false;
                onSiteOnly = false;
                citySpinner.setSelection(0);
                remoteCheckBox.setChecked(false);
                onSiteCheckBox.setChecked(false);
                minPriceInput.setText("");
                maxPriceInput.setText("");
                applyFilters();
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private int parsePrice(String value) {
        if (value.isEmpty()) return 0;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    private void applyFilters() {
        String query = searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        Pattern pricePattern = Pattern.compile("\\d+");
        int visibleCount = 0;
        int visibleMarkers = 0;
        for (int i = 0; i < orderCards.getChildCount(); i++) {
            View card = orderCards.getChildAt(i);
            String text = String.valueOf(card.getTag()).toLowerCase(Locale.ROOT);
            Matcher matcher = pricePattern.matcher(text);
            int price = matcher.find() ? Integer.parseInt(matcher.group()) : 0;
            boolean isRemote = text.contains("дистанц") || text.contains("удалён") || text.contains("удаленно");
            boolean matchesWorkMode = (!remoteOnly && !onSiteOnly)
                    || (remoteOnly && isRemote) || (onSiteOnly && !isRemote);
            boolean matches = text.contains(query)
                    && (selectedCity.isEmpty() || text.contains(selectedCity))
                    && (minPrice == 0 || price >= minPrice)
                    && (maxPrice == 0 || price <= maxPrice)
                    && matchesWorkMode;
            card.setVisibility(matches ? View.VISIBLE : View.GONE);
            if (orderMap != null && orderMap.setOrderVisible(i, matches)) visibleMarkers++;
            if (matches) visibleCount++;
        }
        emptyState.setVisibility(!mapMode && visibleCount == 0 ? View.VISIBLE : View.GONE);
        if (orderMap != null) {
            orderMap.renderOrders();
            mapSummary.setText(getString(R.string.order_map_result_count, visibleMarkers));
            mapHint.setText(visibleMarkers == 0 ? R.string.order_map_empty : R.string.order_map_hint);
        }
        emptyState.bringToFront();
    }

    @Override
    protected void onDestroy() {
        profileExecutor.shutdownNow();
        super.onDestroy();
    }
}
