package com.example.kursach;

import android.os.Bundle;
import android.content.Intent;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewStub;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.graphics.Typeface;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
        searchInput = findViewById(R.id.searchInput);
        getOnBackPressedDispatcher().addCallback(this, pageBackCallback);
        findViewById(R.id.navOrders).setOnClickListener(v -> showPage(R.id.navOrders));
        findViewById(R.id.navChats).setOnClickListener(v -> showPage(R.id.navChats));
        findViewById(R.id.navBalance).setOnClickListener(v -> showPage(R.id.navBalance));
        findViewById(R.id.navSupport).setOnClickListener(v -> showPage(R.id.navSupport));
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
        findViewById(R.id.supportPage).setVisibility(pageId == R.id.navSupport ? View.VISIBLE : View.GONE);
        activePage = pageId;
        setActiveNavigation(pageId);
        pageBackCallback.setEnabled(!showOrders);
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
}
