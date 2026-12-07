package com.example.kursach;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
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
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

import static org.maplibre.android.style.expressions.Expression.concat;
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

public class OrderMapView extends MapView implements DefaultLifecycleObserver {
    private static final String MAP_STYLE = "https://tiles.openfreemap.org/styles/liberty";
    private static final String ORDERS_SOURCE = "order-points";
    private static final String ORDERS_LAYER = "order-pins";
    private static final String POINT_COUNT = "point_count";
    private static final String CLUSTER_IMAGE = "order-cluster-";
    private static final String PIN_IMAGE = "order-pin";
    private static final String ORDER_INDEX = "order-index";
    private static final CameraPosition OVERVIEW = new CameraPosition.Builder()
            .target(new LatLng(53.55, 27.45)).zoom(5).build();
    private static final Point[] ORDER_POINTS = {
            Point.fromLngLat(30.2049, 55.1904),
            Point.fromLngLat(27.5676, 53.9184),
            Point.fromLngLat(30.9754, 52.4345),
            null,
            Point.fromLngLat(27.5435, 53.8919),
            Point.fromLngLat(23.7341, 52.0976)
    };

    private final boolean[] visibleOrders = new boolean[ORDER_POINTS.length];
    private MapLibreMap map;
    private GeoJsonSource markerSource;
    private Consumer<Boolean> onLoadFailure;

    public OrderMapView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void showOrders(IntConsumer openOrder, Consumer<Boolean> onLoadFailure, boolean restoreCamera) {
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
                    openOrder.accept(marker.getNumberProperty(ORDER_INDEX).intValue());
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
            for (int count = 2; count <= ORDER_POINTS.length; count++) {
                style.addImage(CLUSTER_IMAGE + count, createClusterBitmap(count));
            }
            markerSource = new GeoJsonSource(ORDERS_SOURCE, new GeoJsonOptions()
                    .withCluster(true).withClusterRadius(42).withClusterMaxZoom(12));
            style.addSource(markerSource);
            Expression isCluster = has(POINT_COUNT);
            style.addLayer(new SymbolLayer(ORDERS_LAYER, ORDERS_SOURCE).withProperties(
                    iconImage(switchCase(isCluster, concat(literal(CLUSTER_IMAGE),
                            Expression.toString(get(POINT_COUNT))), literal(PIN_IMAGE))),
                    iconAnchor(switchCase(isCluster, literal(ICON_ANCHOR_CENTER),
                            literal(ICON_ANCHOR_BOTTOM))),
                    iconAllowOverlap(true), iconIgnorePlacement(true)));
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

    private Bitmap createClusterBitmap(int count) {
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
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(15 * density);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(Integer.toString(count), center,
                center - (paint.ascent() + paint.descent()) / 2, paint);
        return bitmap;
    }

    boolean setOrderVisible(int orderIndex, boolean visible) {
        if (orderIndex >= ORDER_POINTS.length || ORDER_POINTS[orderIndex] == null) return false;
        visibleOrders[orderIndex] = visible;
        return visible;
    }

    void renderOrders() {
        if (markerSource == null) return;
        List<Feature> markers = new ArrayList<>();
        for (int i = 0; i < ORDER_POINTS.length; i++) {
            if (!visibleOrders[i]) continue;
            Feature marker = Feature.fromGeometry(ORDER_POINTS[i]);
            marker.addNumberProperty(ORDER_INDEX, i);
            markers.add(marker);
        }
        markerSource.setGeoJson(FeatureCollection.fromFeatures(markers));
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
