package com.example.kursach;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.MotionEvent;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.camera.CameraUpdateFactory;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.style.expressions.Expression;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonOptions;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.Point;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

import static org.maplibre.android.style.expressions.Expression.get;
import static org.maplibre.android.style.expressions.Expression.has;
import static org.maplibre.android.style.expressions.Expression.literal;
import static org.maplibre.android.style.expressions.Expression.switchCase;
import static org.maplibre.android.style.layers.Property.ICON_ANCHOR_BOTTOM;
import static org.maplibre.android.style.layers.Property.ICON_ANCHOR_CENTER;
import static org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap;
import static org.maplibre.android.style.layers.PropertyFactory.iconAnchor;
import static org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement;
import static org.maplibre.android.style.layers.PropertyFactory.iconImage;
import static org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap;
import static org.maplibre.android.style.layers.PropertyFactory.textColor;
import static org.maplibre.android.style.layers.PropertyFactory.textField;
import static org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement;
import static org.maplibre.android.style.layers.PropertyFactory.textSize;

public class OrderMapView extends MapView implements DefaultLifecycleObserver {
    private static final String MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty";
    private static final String ORDERS_SOURCE = "order-points";
    private static final String ORDERS_LAYER = "order-pins";
    private static final String POINT_COUNT = "point_count";
    private static final String CLUSTER_IMAGE = "order-cluster";
    private static final String PIN_IMAGE = "order-pin";
    private static final String ORDER_ID = "order-id";
    private static final CameraPosition OVERVIEW = new CameraPosition.Builder()
            .target(new LatLng(53.55, 27.45)).zoom(5).build();
    private List<Feature> orderMarkers = Collections.emptyList();
    private MapLibreMap map;
    private GeoJsonSource markerSource;
    private Consumer<Boolean> onLoadFailure;

    public OrderMapView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void showOrders(LongConsumer openOrder, Consumer<Boolean> onLoadFailure, boolean restoreCamera) {
        this.onLoadFailure = onLoadFailure;
        addOnDidFailLoadingMapListener(message -> onLoadFailure.accept(true));
        getMapAsync(readyMap -> {
            map = readyMap;
            if (!restoreCamera) map.moveCamera(CameraUpdateFactory.newCameraPosition(OVERVIEW));
            map.addOnMapClickListener(point -> {
                if (markerSource == null) return false;
                List<Feature> markers = map.queryRenderedFeatures(
                        map.getProjection().toScreenLocation(point), ORDERS_LAYER);
                if (markers.isEmpty()) return false;
                Feature marker = markers.get(0);
                if (marker.hasProperty(POINT_COUNT)) {
                    Point center = (Point) marker.geometry();
                    double zoom = markerSource.getClusterExpansionZoom(marker);
                    map.animateCamera(CameraUpdateFactory.newLatLngZoom(
                            new LatLng(center.latitude(), center.longitude()), zoom), 350);
                } else {
                    openOrder.accept(Long.parseLong(marker.getStringProperty(ORDER_ID)));
                }
                return true;
            });
            loadMap();
        });
    }

    void loadMap() {
        if (map == null) return;
        markerSource = null;
        onLoadFailure.accept(false);
        map.setStyle(MAP_STYLE, style -> {
            style.addImage(PIN_IMAGE, createPinBitmap());
            style.addImage(CLUSTER_IMAGE, createClusterBitmap());
            markerSource = new GeoJsonSource(ORDERS_SOURCE, new GeoJsonOptions()
                    .withCluster(true).withClusterRadius(42).withClusterMaxZoom(12));
            style.addSource(markerSource);
            Expression isCluster = has(POINT_COUNT);
            style.addLayer(new SymbolLayer(ORDERS_LAYER, ORDERS_SOURCE).withProperties(
                    iconImage(switchCase(isCluster, literal(CLUSTER_IMAGE), literal(PIN_IMAGE))),
                    iconAnchor(switchCase(isCluster, literal(ICON_ANCHOR_CENTER),
                            literal(ICON_ANCHOR_BOTTOM))),
                    iconAllowOverlap(true), iconIgnorePlacement(true),
                    textField(switchCase(isCluster, Expression.toString(get(POINT_COUNT)), literal(""))),
                    textColor(Color.WHITE), textSize(13f), textAllowOverlap(true), textIgnorePlacement(true)));
            renderOrders();
        });
    }

    void resetCamera() {
        if (map != null) map.animateCamera(CameraUpdateFactory.newCameraPosition(OVERVIEW), 350);
    }

    void zoomBy(double levels) {
        if (map != null) map.animateCamera(CameraUpdateFactory.zoomBy(levels), 250);
    }

    private Bitmap createPinBitmap() {
        Drawable drawable = getContext().getDrawable(R.drawable.ic_order_pin);
        Bitmap bitmap = Bitmap.createBitmap(drawable.getIntrinsicWidth(),
                drawable.getIntrinsicHeight(), Bitmap.Config.ARGB_8888);
        drawable.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
        drawable.draw(new Canvas(bitmap));
        return bitmap;
    }

    private Bitmap createClusterBitmap() {
        float density = getResources().getDisplayMetrics().density;
        int size = Math.round(38 * density);
        float center = size / 2f;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(center, center, center, paint);
        paint.setColor(Color.rgb(67, 87, 173));
        canvas.drawCircle(center, center, center - 2 * density, paint);
        return bitmap;
    }

    int setOrders(List<Order> orders) {
        orderMarkers = new ArrayList<>();
        for (Order order : orders) {
            if (!order.hasCoordinates()) continue;
            Feature marker = Feature.fromGeometry(Point.fromLngLat(order.longitude, order.latitude));
            marker.addStringProperty(ORDER_ID, Long.toString(order.id));
            orderMarkers.add(marker);
        }
        renderOrders();
        return orderMarkers.size();
    }

    private void renderOrders() {
        if (markerSource == null) return;
        markerSource.setGeoJson(FeatureCollection.fromFeatures(orderMarkers));
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        onStart();
    }

    @Override
    public void onResume(@NonNull LifecycleOwner owner) {
        onResume();
    }

    @Override
    public void onPause(@NonNull LifecycleOwner owner) {
        onPause();
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        onStop();
    }

    @Override
    public void onDestroy(@NonNull LifecycleOwner owner) {
        onDestroy();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            requestDisallowInterceptTouchEvent(true);
        }
        return super.dispatchTouchEvent(event);
    }
}
