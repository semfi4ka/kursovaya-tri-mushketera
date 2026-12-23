package com.example.kursach;

import android.os.Bundle;
import android.content.Intent;
import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.LruCache;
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
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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

public class MainActivity extends AppCompatActivity implements View.OnClickListener {
    private static final String ACTIVE_PAGE = "active_page";
    private static final String MAP_OPEN = "map_open";
    private static final String MAP_VIEW_STATE = "map_view_state";
    private EditText searchInput;
    private LinearLayout orderCards;
    private LinearLayout chatsList;
    private TextView ordersStatus;
    private TextView chatsStatus;
    private View mapContent;
    private OrderMapView orderMap;
    private TextView mapHint;
    private TextView mapSummary;
    private boolean mapMode;
    private String selectedCity = "";
    private int minPrice = -1;
    private int maxPrice = -1;
    private boolean remoteOnly;
    private boolean onSiteOnly;
    private List<Order> orders = Collections.emptyList();
    private boolean loadingCities;
    private boolean ordersLoaded;
    private int orderRequest;
    private Future<?> ordersCall;
    private Future<?> imageCall;
    private final Handler orderHandler = new Handler(Looper.getMainLooper());
    private final Runnable loadOrders = this::loadOrders;
    private final Runnable refreshChats = new Runnable() {
        @Override
        public void run() {
            loadChats();
            chatsList.postDelayed(this, 10000);
        }
    };
    private final ExecutorService ordersExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService imagesExecutor = Executors.newSingleThreadExecutor();
    private final ChatApiClient chatApi = new ChatApiClient(this);
    private final LruCache<Long, Bitmap> orderImages = new LruCache<Long, Bitmap>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(Long key, Bitmap bitmap) {
            return bitmap.getByteCount();
        }
    };
    private int activePage;
    private long userId;
    private String sessionCookie;
    private boolean chatsLoading;
    private boolean employer;
    private ActivityResultLauncher<Intent> orderDetails;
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
        if (savedInstanceState == null) {
            userId = getIntent().getLongExtra("user_id", 0L);
        } else {
            userId = savedInstanceState.getLong("profile_user_id",
                    getIntent().getLongExtra("user_id", 0L));
        }
        sessionCookie = getIntent().getStringExtra(AuthApiClient.EXTRA_SESSION_COOKIE);
        employer = sessionCookie != null && "EMPLOYER".equals(getIntent().getStringExtra(AuthApiClient.EXTRA_ROLE));
        orderDetails = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            if (result.getResultCode() != RESULT_OK || result.getData() == null) return;
            orderImages.remove(result.getData().getLongExtra(OrderDetailsActivity.EXTRA_ID, 0));
            scheduleOrders(0);
        });
        ActivityResultLauncher<Intent> createVacancy = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() != RESULT_OK) return;
                    selectedCity = "";
                    minPrice = -1;
                    maxPrice = -1;
                    remoteOnly = false;
                    onSiteOnly = false;
                    searchInput.setText("");
                    setMapMode(false);
                    showPage(R.id.navOrders);
                    findViewById(R.id.orderFeed).scrollTo(0, 0);
                    scheduleOrders(0);
                    Toast.makeText(this, R.string.vacancy_published, Toast.LENGTH_SHORT).show();
                });
        View addVacancy = findViewById(R.id.addVacancy);
        if (employer) {
            addVacancy.setVisibility(View.VISIBLE);
            addVacancy.setOnClickListener(v -> {
                Intent intent = new Intent(this, CreateVacancyActivity.class);
                intent.putExtra(AuthApiClient.EXTRA_SESSION_COOKIE, sessionCookie);
                createVacancy.launch(intent);
            });
        }
        if (savedInstanceState != null) {
            selectedCity = savedInstanceState.getString("order_city", "");
            minPrice = savedInstanceState.getInt("order_min_price", -1);
            maxPrice = savedInstanceState.getInt("order_max_price", -1);
            remoteOnly = savedInstanceState.getBoolean("order_remote");
            onSiteOnly = savedInstanceState.getBoolean("order_on_site");
        }
        photoPicker = registerForActivityResult(new ActivityResultContracts.GetContent(),
                new androidx.activity.result.ActivityResultCallback<Uri>() {
                    @Override
                    public void onActivityResult(Uri uri) {
                        onPhotoSelected(uri);
                    }
                });
        searchInput = findViewById(R.id.searchInput);
        chatsList = findViewById(R.id.chatsList);
        chatsStatus = findViewById(R.id.chatsStatus);
        if (employer) bindEmployerInterface();
        getOnBackPressedDispatcher().addCallback(this, pageBackCallback);
        findViewById(R.id.navOrders).setOnClickListener(v -> showPage(R.id.navOrders));
        findViewById(R.id.navChats).setOnClickListener(v -> showPage(R.id.navChats));
        findViewById(R.id.navBalance).setOnClickListener(v -> showPage(R.id.navBalance));
        findViewById(R.id.navProfile).setOnClickListener(this);
        findViewById(R.id.navSupport).setOnClickListener(v -> showPage(R.id.navSupport));
        bindProfileActions();
        findViewById(R.id.supportHelp).setOnClickListener(v ->
                new HelpSheet().showNow(getSupportFragmentManager(), "support_help"));
        findViewById(R.id.supportAbout).setOnClickListener(v ->
                startActivity(new Intent(this, AboutActivity.class)));
        showPage(savedInstanceState == null ? R.id.navOrders
                : savedInstanceState.getInt(ACTIVE_PAGE, R.id.navOrders));
        orderCards = findViewById(R.id.orderCards);
        ordersStatus = findViewById(R.id.ordersStatus);
        mapContent = findViewById(R.id.mapContent);
        mapHint = findViewById(R.id.mapHint);
        mapSummary = findViewById(R.id.mapSummary);
        findViewById(R.id.listTab).setOnClickListener(v -> setMapMode(false));
        findViewById(R.id.mapTab).setOnClickListener(v -> setMapMode(true));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                scheduleOrders(300);
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        findViewById(R.id.filterButton).setOnClickListener(v -> loadFilterCities());
        boolean restoreMap = !employer && savedInstanceState != null && savedInstanceState.getBoolean(MAP_OPEN);
        if (restoreMap) prepareMap(savedInstanceState.getBundle(MAP_VIEW_STATE));
        setMapMode(restoreMap);
        scheduleOrders(0);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
    }

    private void bindEmployerInterface() {
        findViewById(R.id.employerHeading).setVisibility(View.VISIBLE);
        findViewById(R.id.orderViewSwitch).setVisibility(View.GONE);
        findViewById(R.id.filterButton).setVisibility(View.GONE);
        findViewById(R.id.navBalance).setVisibility(View.GONE);
        searchInput.setHint(R.string.vacancy_search);
        setNavigationLabel(R.id.navOrders, R.string.vacancy_nav_label);
        setNavigationLabel(R.id.navProfile, R.string.employer_profile);
        ((TextView) findViewById(R.id.profileHeading)).setText(R.string.employer_profile);
        findViewById(R.id.profileEmployerRole).setVisibility(View.VISIBLE);
        findViewById(R.id.profileWorkerRatings).setVisibility(View.GONE);
        findViewById(R.id.profileStatistics).setVisibility(View.GONE);
        findViewById(R.id.profileClientNotesCard).setVisibility(View.GONE);
    }

    private void setNavigationLabel(int navId, int label) {
        LinearLayout item = findViewById(navId);
        item.setContentDescription(getString(label));
        ((TextView) item.getChildAt(1)).setText(label);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(ACTIVE_PAGE, activePage);
        outState.putLong("profile_user_id", userId);
        outState.putBoolean(MAP_OPEN, mapMode);
        outState.putString("order_city", selectedCity);
        outState.putInt("order_min_price", minPrice);
        outState.putInt("order_max_price", maxPrice);
        outState.putBoolean("order_remote", remoteOnly);
        outState.putBoolean("order_on_site", onSiteOnly);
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
        updateMapOrders();
    }

    private void showPage(int pageId) {
        if (employer && pageId == R.id.navBalance) pageId = R.id.navOrders;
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
        if (pageId == R.id.navChats) loadChats();
    }

    private void loadChats() {
        if (sessionCookie == null || userId <= 0) {
            chatsList.removeAllViews();
            setUnreadChatBadge(false);
            showChatStatus(R.string.chats_login);
            return;
        }
        if (chatsLoading) return;
        chatsLoading = true;
        if (chatsList.getChildCount() == 0) showChatStatus(R.string.chats_loading);
        chatApi.list(sessionCookie, this::showChats, error -> {
            chatsLoading = false;
            showChatStatus(R.string.chats_load_failed);
            chatsStatus.setOnClickListener(view -> loadChats());
        });
    }

    private void showChatStatus(int text) {
        chatsStatus.setText(text);
        chatsStatus.setVisibility(View.VISIBLE);
    }

    private void showChats(List<ChatApiClient.ChatSummary> chats) {
        chatsLoading = false;
        chatsStatus.setOnClickListener(null);
        chatsStatus.setVisibility(View.GONE);
        boolean unread = false;
        if (activePage == R.id.navChats) chatsList.removeAllViews();
        for (ChatApiClient.ChatSummary chat : chats) {
            if (chat.unread) unread = true;
            if (activePage == R.id.navChats) addChat(chat);
        }
        setUnreadChatBadge(unread);
        if (chats.isEmpty()) showChatStatus(R.string.chats_empty);
    }

    private void addChat(ChatApiClient.ChatSummary chat) {
        View row = getLayoutInflater().inflate(R.layout.item_chat, chatsList, false);
        TextView avatar = row.findViewById(R.id.chatRowAvatar);
        TextView participant = row.findViewById(R.id.chatRowParticipant);
        TextView order = row.findViewById(R.id.chatRowOrder);
        TextView preview = row.findViewById(R.id.chatRowPreview);

        avatar.setText("?");
        if (!chat.participantName.isEmpty()) {
            avatar.setText(chat.participantName.substring(0, 1).toUpperCase());
        }
        participant.setText(chat.participantName);
        order.setText(chat.orderTitle);
        preview.setText(chat.lastMessage);
        if (chat.unread) row.findViewById(R.id.chatUnreadBadge).setVisibility(View.VISIBLE);
        row.setOnClickListener(view -> openChat(chat));
        chatsList.addView(row);
    }

    private void setUnreadChatBadge(boolean unread) {
        View badge = findViewById(R.id.navChatsBadge);
        if (badge != null) badge.setVisibility(unread ? View.VISIBLE : View.GONE);
    }

    private void openChat(ChatApiClient.ChatSummary chat) {
        Intent intent = new Intent(this, ChatActivity.class);
        intent.putExtra(ChatActivity.EXTRA_CHAT_ID, chat.id);
        intent.putExtra(ChatActivity.EXTRA_CHAT_PARTICIPANT, chat.participantName);
        intent.putExtra(ChatActivity.EXTRA_CHAT_ORDER_TITLE, chat.orderTitle);
        intent.putExtra(ChatActivity.EXTRA_USER_ID, userId);
        intent.putExtra(AuthApiClient.EXTRA_SESSION_COOKIE, sessionCookie);
        startActivity(intent);
    }

    private void bindProfileActions() {
        profilePhotoView = findViewById(R.id.profilePhoto);
        profilePhotoButton = findViewById(R.id.profilePhotoButton);
        profilePhotoButton.setOnClickListener(this);
        findViewById(R.id.profileGuestLogin).setOnClickListener(this);
        findViewById(R.id.profileIntroAction).setOnClickListener(this);
        findViewById(R.id.profileEditName).setOnClickListener(this);
        findViewById(R.id.profileEditAbout).setOnClickListener(this);
        findViewById(R.id.profileEditClientNotes).setOnClickListener(this);
        findViewById(R.id.profileStatistics).setOnClickListener(this);
        findViewById(R.id.profileShare).setOnClickListener(this);
        findViewById(R.id.profileSettings).setOnClickListener(this);
        findViewById(R.id.profileClientNotesHeader).setOnClickListener(this);
    }

    @Override
    public void onClick(View view) {
        int id = view.getId();
        if (id == R.id.navProfile) {
            showPage(R.id.navProfile);
        } else if (id == R.id.profilePhotoButton) {
            if (userId <= 0L) {
                Toast.makeText(this, "Войдите в аккаунт, чтобы добавить фото",
                        Toast.LENGTH_SHORT).show();
            } else {
                photoPicker.launch("image/*");
            }
        } else if (id == R.id.profileGuestLogin) {
            openLoginFromProfile();
        } else if (id == R.id.profileIntroAction
                || id == R.id.profileEditName
                || id == R.id.profileEditAbout
                || id == R.id.profileEditClientNotes) {
            showProfileEditor();
        } else if (id == R.id.profileStatistics) {
            showProfileStatistics();
        } else if (id == R.id.profileShare) {
            shareProfile();
        } else if (id == R.id.profileSettings) {
            showProfileSettings();
        } else if (id == R.id.profileClientNotesHeader) {
            toggleClientNotes();
        }
    }

    private void showProfileStatistics() {
        new AlertDialog.Builder(this)
                .setTitle("Моя статистика")
                .setMessage("Оценки и отзывы появятся после первых выполненных заказов.")
                .setPositiveButton("Понятно", null)
                .show();
    }

    private void showProfile() {
        boolean signedIn = userId > 0L;
        if (signedIn) {
            findViewById(R.id.profileGuestState).setVisibility(View.GONE);
            findViewById(R.id.profileSections).setVisibility(View.VISIBLE);
        } else {
            findViewById(R.id.profileGuestState).setVisibility(View.VISIBLE);
            findViewById(R.id.profileSections).setVisibility(View.GONE);
        }
        if (signedIn && !profileLoaded && !profileLoading) loadProfile();
    }

    private void loadProfile() {
        profileLoading = true;
        ((TextView) findViewById(R.id.profileFullName)).setText("Загрузка анкеты…");
        profileExecutor.execute(new Runnable() {
            @Override
            public void run() {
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
                            // Keep profile details available if the photo request fails.
                        }
                    }
                } catch (IOException | JSONException exception) {
                    failure = exception;
                }
                final JSONObject resultProfile = profile;
                final Bitmap resultPhoto = photo;
                final Exception resultFailure = failure;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        profileLoading = false;
                        if (isFinishing()) return;
                        if (resultFailure != null || resultProfile == null) {
                            profileLoaded = false;
                            ((TextView) findViewById(R.id.profileFullName))
                                    .setText("Не удалось загрузить анкету");
                            Toast.makeText(MainActivity.this,
                                    "Проверьте подключение к локальному серверу и откройте анкету ещё раз",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        loadedProfile = resultProfile;
                        profileBitmap = resultPhoto;
                        profileLoaded = true;
                        renderProfile();
                    }
                });
            }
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
        TextView aboutView = findViewById(R.id.profileAboutText);
        if (about.isEmpty()) {
            if (employer) {
                aboutView.setText(getString(R.string.employer_profile_about_hint));
            } else {
                aboutView.setText("Добавьте пару слов о себе, своих навыках и желаемой подработке.");
            }
        } else {
            aboutView.setText(about);
        }
        String clientNotes = profileText("clientNotes").trim();
        if (clientNotes.isEmpty()) {
            ((TextView) findViewById(R.id.profileClientNotesText))
                    .setText("Напишите, что поможет заказчику подготовиться к работе с вами.");
            ((TextView) findViewById(R.id.profileEditClientNotes)).setText("Добавить информацию");
        } else {
            ((TextView) findViewById(R.id.profileClientNotesText)).setText(clientNotes);
            ((TextView) findViewById(R.id.profileEditClientNotes)).setText("Изменить информацию");
        }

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
        if (!employer && needsProfileDetails) {
            findViewById(R.id.profileIntroCard).setVisibility(View.VISIBLE);
        } else {
            findViewById(R.id.profileIntroCard).setVisibility(View.GONE);
        }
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
        if (loadedProfile == null || loadedProfile.isNull(key)) {
            return "";
        }
        return loadedProfile.optString(key, "");
    }

    private String formatBirthDate(String value) {
        if (value == null || value.length() < 10) {
            return "Не указана";
        }
        return value.substring(8, 10) + "." + value.substring(5, 7) + "." + value.substring(0, 4);
    }

    private void toggleClientNotes() {
        clientNotesExpanded = !clientNotesExpanded;
        if (clientNotesExpanded) {
            findViewById(R.id.profileClientNotesBody).setVisibility(View.VISIBLE);
            ((TextView) findViewById(R.id.profileClientNotesToggle)).setText("−");
            findViewById(R.id.profileClientNotesHeader)
                    .setContentDescription("Свернуть информацию для заказчика");
        } else {
            findViewById(R.id.profileClientNotesBody).setVisibility(View.GONE);
            ((TextView) findViewById(R.id.profileClientNotesToggle)).setText("＋");
            findViewById(R.id.profileClientNotesHeader)
                    .setContentDescription("Развернуть информацию для заказчика");
        }
    }

    private void showProfileSettings() {
        if (userId <= 0L) {
            openLoginFromProfile();
            return;
        }
        String title = "Настройки анкеты";
        String editLabel = "Редактировать анкету";
        if (employer) {
            title = getString(R.string.employer_profile_settings);
            editLabel = getString(R.string.employer_profile_edit);
        }
        String[] options = {editLabel, "Выйти из аккаунта"};
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(options, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int index) {
                        if (index == 0) {
                            showProfileEditor();
                        } else {
                            openLoginFromProfile();
                        }
                    }
                })
                .show();
    }

    private void openLoginFromProfile() {
        if (sessionCookie != null) {
            String cookie = sessionCookie;
            new Thread(new Runnable() {
                @Override
                public void run() {
                    AuthApiClient.logout(cookie);
                }
            }).start();
        }
        startActivity(new Intent(this, AuthActivity.class));
        finish();
    }

    private void shareProfile() {
        if (loadedProfile == null) return;
        String fullName = joinName(loadedProfile.optString("surname", ""),
                loadedProfile.optString("firstName", ""), loadedProfile.optString("patronymic", ""));
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        String shareText;
        String chooserTitle;
        if (employer) {
            shareText = getString(R.string.employer_profile_share_text, fullName);
            chooserTitle = getString(R.string.employer_profile_share);
        } else {
            shareText = fullName + " — анкета исполнителя в приложении «Подработка»";
            chooserTitle = "Поделиться анкетой";
        }
        share.putExtra(Intent.EXTRA_TEXT, shareText);
        startActivity(Intent.createChooser(share, chooserTitle));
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
        if (employer) {
            about.setHint(R.string.employer_profile_about_hint);
            clientNotes.setVisibility(View.GONE);
        }
        surname.setText(profileText("surname"));
        firstName.setText(profileText("firstName"));
        patronymic.setText(profileText("patronymic"));
        about.setText(profileText("about"));
        clientNotes.setText(profileText("clientNotes"));

        String title = "Редактировать анкету";
        if (employer) {
            title = getString(R.string.employer_profile_edit);
        }
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(editor)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Сохранить", null)
                .create();
        dialog.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            @Override
            public void onShow(android.content.DialogInterface ignored) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View button) {
                                saveProfileChanges(dialog, button, surname, firstName,
                                        patronymic, about, clientNotes);
                            }
                        });
            }
        });
        dialog.show();
    }

    private void saveProfileChanges(AlertDialog dialog, View button, EditText surname,
                                    EditText firstName, EditText patronymic,
                                    EditText about, EditText clientNotes) {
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
        profileExecutor.execute(new Runnable() {
            @Override
            public void run() {
                Exception failure = null;
                try {
                    ProfileApiClient.saveProfile(userId, update);
                } catch (IOException exception) {
                    failure = exception;
                }
                final Exception resultFailure = failure;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        button.setEnabled(true);
                        if (resultFailure != null) {
                            String message = resultFailure.getMessage();
                            if (message == null) {
                                message = "Не удалось сохранить анкету";
                            }
                            Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                            return;
                        }
                        loadedProfile = updateProfileJson(loadedProfile, update);
                        renderProfile();
                        dialog.dismiss();
                        Toast.makeText(MainActivity.this, "Анкета сохранена",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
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
        profileExecutor.execute(new Runnable() {
            @Override
            public void run() {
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
                final byte[] resultBytes = photoBytes;
                final Bitmap resultPhoto = newPhoto;
                final Exception resultFailure = failure;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        profilePhotoButton.setEnabled(true);
                        profilePhotoButton.setAlpha(1f);
                        if (isFinishing()) return;
                        if (resultFailure != null || resultPhoto == null) {
                            String message = "Не удалось обработать это изображение";
                            if (resultFailure != null && resultFailure.getMessage() != null) {
                                message = resultFailure.getMessage();
                            } else if (resultFailure != null) {
                                message = "Не удалось сохранить фото";
                            }
                            Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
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
                        Toast.makeText(MainActivity.this, "Фото сохранено в анкете",
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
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
            View iconContainer = item.getChildAt(0);
            iconContainer.setSelected(selected);
            ImageView icon = iconContainer instanceof ImageView
                    ? (ImageView) iconContainer : iconContainer.findViewById(R.id.navChatsIcon);
            if (icon != null) icon.setSelected(selected);
            item.getChildAt(1).setSelected(selected);
        }
    }

    private void setMapMode(boolean showMap) {
        mapMode = showMap;
        orderCards.setVisibility(showMap ? View.GONE : View.VISIBLE);
        findViewById(R.id.orderCategories).setVisibility(showMap || employer ? View.GONE : View.VISIBLE);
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
    }

    private void openOrderDetails(long orderId) {
        Intent intent = new Intent(this, OrderDetailsActivity.class);
        intent.putExtra(OrderDetailsActivity.EXTRA_ID, orderId);
        intent.putExtra("user_id", userId);
        intent.putExtra(AuthApiClient.EXTRA_ROLE, getIntent().getStringExtra(AuthApiClient.EXTRA_ROLE));
        intent.putExtra(AuthApiClient.EXTRA_SESSION_COOKIE, sessionCookie);
        orderDetails.launch(intent);
    }

    private void loadFilterCities() {
        if (loadingCities) return;
        loadingCities = true;
        ordersExecutor.execute(() -> {
            List<String> cities;
            try {
                cities = OrderApiClient.cities();
            } catch (IOException | JSONException failure) {
                cities = null;
            }
            List<String> result = cities;
            runOnUiThread(() -> {
                loadingCities = false;
                if (isFinishing() || isDestroyed() || activePage != R.id.navOrders) return;
                if (result == null) {
                    Toast.makeText(this, R.string.order_cities_load_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                showFilters(result);
            });
        });
    }

    private void showFilters(List<String> cities) {
        View content = LayoutInflater.from(this).inflate(R.layout.dialog_filters, null);
        Spinner citySpinner = content.findViewById(R.id.citySpinner);
        CheckBox remoteCheckBox = content.findViewById(R.id.remoteCheckBox);
        CheckBox onSiteCheckBox = content.findViewById(R.id.onSiteCheckBox);
        EditText minPriceInput = content.findViewById(R.id.minPriceInput);
        EditText maxPriceInput = content.findViewById(R.id.maxPriceInput);

        List<String> cityOptions = new ArrayList<>();
        cityOptions.add(getString(R.string.order_any_city));
        cityOptions.addAll(cities);
        if (!selectedCity.isEmpty() && !cityOptions.contains(selectedCity)) {
            cityOptions.add(selectedCity);
        }
        ArrayAdapter<String> citiesAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, cityOptions);
        citiesAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        citySpinner.setAdapter(citiesAdapter);
        citySpinner.setSelection(Math.max(0, cityOptions.indexOf(selectedCity)));
        remoteCheckBox.setChecked(remoteOnly);
        onSiteCheckBox.setChecked(onSiteOnly);
        if (minPrice >= 0) minPriceInput.setText(String.valueOf(minPrice));
        if (maxPrice >= 0) maxPriceInput.setText(String.valueOf(maxPrice));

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
                int newMin;
                int newMax;
                try {
                    newMin = parsePrice(minText);
                    newMax = parsePrice(maxText);
                } catch (NumberFormatException invalidPrice) {
                    Toast.makeText(this, "Введите корректную цену", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (newMin >= 0 && newMax >= 0 && newMin > newMax) {
                    Toast.makeText(this, "Цена «От» не может быть больше цены «До»", Toast.LENGTH_SHORT).show();
                    return;
                }
                selectedCity = citySpinner.getSelectedItemPosition() == 0
                        ? "" : cityOptions.get(citySpinner.getSelectedItemPosition());
                remoteOnly = remoteCheckBox.isChecked();
                onSiteOnly = onSiteCheckBox.isChecked();
                minPrice = newMin;
                maxPrice = newMax;
                scheduleOrders(0);
                dialog.dismiss();
            });
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                selectedCity = "";
                minPrice = -1;
                maxPrice = -1;
                remoteOnly = false;
                onSiteOnly = false;
                citySpinner.setSelection(0);
                remoteCheckBox.setChecked(false);
                onSiteCheckBox.setChecked(false);
                minPriceInput.setText("");
                maxPriceInput.setText("");
                scheduleOrders(0);
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private int parsePrice(String value) {
        if (value.isEmpty()) return -1;
        int price = Integer.parseInt(value);
        if (price < 0) throw new NumberFormatException("Negative price");
        return price;
    }

    private void scheduleOrders(long delayMs) {
        orderRequest++;
        orderHandler.removeCallbacks(loadOrders);
        if (ordersCall != null) ordersCall.cancel(true);
        if (imageCall != null) imageCall.cancel(true);
        ordersLoaded = false;
        orders = Collections.emptyList();
        orderCards.removeAllViews();
        showOrdersStatus(R.string.orders_loading, null);
        updateMapOrders();
        orderHandler.postDelayed(loadOrders, delayMs);
    }

    private void loadOrders() {
        int request = orderRequest;
        String query = searchInput.getText().toString().trim();
        String city = selectedCity;
        int minimum = minPrice;
        int maximum = maxPrice;
        String mode = remoteOnly == onSiteOnly ? null : remoteOnly ? "REMOTE" : "ON_SITE";
        ordersCall = ordersExecutor.submit(() -> {
            List<Order> result;
            try {
                result = employer ? OrderApiClient.listOwned(query, sessionCookie)
                        : OrderApiClient.list(query, city, minimum, maximum, mode);
            } catch (IOException | JSONException failure) {
                runOnUiThread(() -> {
                    if (isCurrentOrderRequest(request)) {
                        showOrdersStatus(R.string.orders_load_failed, view -> scheduleOrders(0));
                    }
                });
                return;
            }
            runOnUiThread(() -> {
                if (!isCurrentOrderRequest(request)) return;
                orders = result;
                ordersLoaded = true;
                renderOrderCards(request);
                updateMapOrders();
                int emptyMessage = !employer ? R.string.orders_empty
                        : query.isEmpty() ? R.string.vacancy_empty : R.string.vacancy_search_empty;
                showOrdersStatus(orders.isEmpty() ? emptyMessage : 0, null);
            });
        });
    }

    private boolean isCurrentOrderRequest(int request) {
        return request == orderRequest && !isFinishing() && !isDestroyed();
    }

    private void showOrdersStatus(int message, View.OnClickListener retry) {
        ordersStatus.setVisibility(message == 0 ? View.GONE : View.VISIBLE);
        if (message != 0) ordersStatus.setText(message);
        ordersStatus.setOnClickListener(retry);
        ordersStatus.setClickable(retry != null);
        ordersStatus.setFocusable(retry != null);
    }

    private void renderOrderCards(int request) {
        LayoutInflater inflater = getLayoutInflater();
        ArrayList<Long> pendingImageIds = new ArrayList<>();
        ArrayList<ImageView> pendingImageViews = new ArrayList<>();
        for (Order order : orders) {
            View card = inflater.inflate(R.layout.item_order, orderCards, false);
            ((TextView) card.findViewById(R.id.orderDate)).setText(order.dateLabel(this, employer));
            ((TextView) card.findViewById(R.id.orderTitle)).setText(order.title);
            ((TextView) card.findViewById(R.id.orderDescription)).setText(order.description);
            ((TextView) card.findViewById(R.id.orderPayout)).setText(order.payoutLabel(this));
            ((TextView) card.findViewById(R.id.orderLocation)).setText(order.locationLabel(this));
            if (employer) {
                View manage = card.findViewById(R.id.vacancyManageLabel);
                manage.setVisibility(View.VISIBLE);
                manage.setOnClickListener(view -> openOrderDetails(order.id));
            }
            card.setOnClickListener(view -> openOrderDetails(order.id));
            orderCards.addView(card);
            if (!order.hasImage) continue;
            ImageView image = card.findViewById(R.id.orderImage);
            Bitmap bitmap = orderImages.get(order.id);
            if (bitmap == null) {
                pendingImageIds.add(order.id);
                pendingImageViews.add(image);
            } else {
                image.setImageBitmap(bitmap);
                image.setVisibility(View.VISIBLE);
            }
        }
        if (pendingImageIds.isEmpty()) return;
        imageCall = imagesExecutor.submit(new Runnable() {
            @Override
            public void run() {
                for (int index = 0; index < pendingImageIds.size(); index++) {
                    if (Thread.currentThread().isInterrupted()) return;
                    final long orderId = pendingImageIds.get(index);
                    final ImageView imageView = pendingImageViews.get(index);
                    try {
                        final Bitmap bitmap = OrderApiClient.loadImage(orderId);
                        if (bitmap == null) continue;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (!isCurrentOrderRequest(request)) return;
                                orderImages.put(orderId, bitmap);
                                imageView.setImageBitmap(bitmap);
                                imageView.setVisibility(View.VISIBLE);
                            }
                        });
                    } catch (IOException ignored) {
                        // The order stays visible if its illustration couldn't be loaded.
                    }
                }
            }
        });
    }

    private void updateMapOrders() {
        if (orderMap == null) return;
        int markers = orderMap.setOrders(orders);
        mapSummary.setVisibility(ordersLoaded ? View.VISIBLE : View.GONE);
        mapHint.setVisibility(ordersLoaded ? View.VISIBLE : View.INVISIBLE);
        mapSummary.setText(getString(R.string.order_map_result_count, markers));
        mapHint.setText(markers == 0 ? R.string.order_map_empty : R.string.order_map_hint);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (chatsList != null && sessionCookie != null) {
            chatsList.removeCallbacks(refreshChats);
            loadChats();
            chatsList.postDelayed(refreshChats, 10000);
        }
    }

    @Override
    protected void onPause() {
        if (chatsList != null) chatsList.removeCallbacks(refreshChats);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (chatsList != null) chatsList.removeCallbacks(refreshChats);
        orderHandler.removeCallbacks(loadOrders);
        ordersExecutor.shutdownNow();
        imagesExecutor.shutdownNow();
        chatApi.close();
        profileExecutor.shutdownNow();
        super.onDestroy();
    }
}
