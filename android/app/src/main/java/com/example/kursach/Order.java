package com.example.kursach;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Order {
    final long id;
    final String publishedOn;
    final boolean newOrder;
    final String title;
    final String description;
    final String city;
    final boolean remote;
    final Integer payout;
    final Double latitude;
    final Double longitude;
    final boolean hasImage;
    final boolean hasEmployer;

    Order(JSONObject data) throws JSONException {
        id = data.getLong("id");
        publishedOn = data.getString("publishedOn");
        newOrder = data.getBoolean("newOrder");
        title = data.getString("title");
        description = data.getString("description");
        city = data.isNull("city") ? null : data.getString("city");
        remote = "REMOTE".equals(data.getString("workMode"));
        payout = data.isNull("payout") ? null : data.getInt("payout");
        latitude = data.isNull("latitude") ? null : data.getDouble("latitude");
        longitude = data.isNull("longitude") ? null : data.getDouble("longitude");
        hasImage = data.getBoolean("hasImage");
        hasEmployer = data.optBoolean("hasEmployer");
    }

    String dateLabel(Context context, boolean employer) {
        String dateLabel = publishedOn;
        try {
            Date date = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(publishedOn);
            if (date != null) {
                dateLabel = new SimpleDateFormat("d MMMM", Locale.forLanguageTag("ru")).format(date);
            }
        } catch (ParseException ignored) {
            // Display the original value if the server sends an unfamiliar date format.
        }
        if (employer) return context.getString(R.string.vacancy_published_date, dateLabel);
        return newOrder ? context.getString(R.string.order_new_date, dateLabel) : dateLabel;
    }

    String payoutLabel(Context context) {
        return payout == null ? context.getString(R.string.order_no_payout)
                : context.getString(R.string.order_payout_amount, payout);
    }

    String workModeLabel(Context context) {
        return context.getString(remote ? R.string.order_remote : R.string.order_on_site);
    }

    String locationLabel(Context context) {
        if (city == null) return workModeLabel(context);
        return remote ? context.getString(R.string.order_location_format, workModeLabel(context), city)
                : context.getString(R.string.order_location_format, city, workModeLabel(context));
    }

    boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }
}
