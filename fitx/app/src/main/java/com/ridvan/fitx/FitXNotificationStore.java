
package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class FitXNotificationStore {

    private static final String PREFS_NAME =
            "fitx_notification_history";

    private static final String KEY_ITEMS =
            "delivered_reminders";

    private static final int MAX_ITEMS = 100;

    private FitXNotificationStore() {
    }

    public static final class Item {

        public final int type;
        public final long questDayMillis;
        public final long deliveredAt;
        public final String title;
        public final String message;
        public final boolean read;

        private Item(
                int type,
                long questDayMillis,
                long deliveredAt,
                String title,
                String message,
                boolean read) {

            this.type = type;
            this.questDayMillis = questDayMillis;
            this.deliveredAt = deliveredAt;
            this.title = title;
            this.message = message;
            this.read = read;
        }
    }

    private static SharedPreferences prefs(Context context) {

        return context.getApplicationContext()
                .getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
                );
    }

    private static JSONArray load(Context context) {

        String json = prefs(context).getString(
                KEY_ITEMS,
                "[]"
        );

        try {
            return new JSONArray(json);

        } catch (JSONException ignored) {
            return new JSONArray();
        }
    }

    // Save a notification after Android accepts it.

    public static synchronized void addDelivered(
            Context context,
            int type,
            long questDayMillis,
            String title,
            String message) {

        JSONArray oldItems = load(context);

        // Prevent duplicate entries for
        // the same reminder and quest day.

        for (int i = 0; i < oldItems.length(); i++) {

            JSONObject old =
                    oldItems.optJSONObject(i);

            if (old != null
                    && old.optInt("type", -1) == type
                    && old.optLong(
                    "questDayMillis",
                    -1L
            ) == questDayMillis) {

                return;
            }
        }

        JSONObject fresh = new JSONObject();

        try {

            fresh.put("type", type);
            fresh.put("questDayMillis", questDayMillis);
            fresh.put(
                    "deliveredAt",
                    System.currentTimeMillis()
            );
            fresh.put("title", title);
            fresh.put("message", message);
            fresh.put("read", false);

        } catch (JSONException ignored) {
            return;
        }

        JSONArray updated = new JSONArray();

        // Newest entry first.
        updated.put(fresh);

        for (int i = 0;
             i < oldItems.length()
                     && updated.length() < MAX_ITEMS;
             i++) {

            JSONObject old =
                    oldItems.optJSONObject(i);

            if (old != null) {
                updated.put(old);
            }
        }

        prefs(context)
                .edit()
                .putString(KEY_ITEMS, updated.toString())
                .commit();
    }

    // Load saved history.

    public static synchronized List<Item> getAll(
            Context context) {

        JSONArray items = load(context);

        List<Item> result = new ArrayList<>();

        for (int i = 0; i < items.length(); i++) {

            JSONObject entry =
                    items.optJSONObject(i);

            if (entry == null) {
                continue;
            }

            result.add(
                    new Item(
                            entry.optInt("type", 0),
                            entry.optLong(
                                    "questDayMillis",
                                    0L
                            ),
                            entry.optLong(
                                    "deliveredAt",
                                    0L
                            ),
                            entry.optString(
                                    "title",
                                    "FitX Reminder"
                            ),
                            entry.optString(
                                    "message",
                                    ""
                            ),
                            entry.optBoolean(
                                    "read",
                                    true
                            )
                    )
            );
        }

        return result;
    }

    // Count unread notifications.

    public static synchronized int getUnreadCount(
            Context context) {

        JSONArray items = load(context);

        int count = 0;

        for (int i = 0; i < items.length(); i++) {

            JSONObject item =
                    items.optJSONObject(i);

            if (item != null
                    && !item.optBoolean("read", true)) {

                count++;
            }
        }

        return count;
    }

    // Mark history as read.

    public static synchronized void markAllRead(
            Context context) {

        JSONArray items = load(context);

        boolean changed = false;

        for (int i = 0; i < items.length(); i++) {

            JSONObject item =
                    items.optJSONObject(i);

            if (item == null
                    || item.optBoolean("read", true)) {

                continue;
            }

            try {

                item.put("read", true);
                changed = true;

            } catch (JSONException ignored) {
                // Ignore malformed records.
            }
        }

        if (changed) {

            prefs(context)
                    .edit()
                    .putString(KEY_ITEMS, items.toString())
                    .apply();
        }
    }

    // Clear only in-app history.
    // Future reminders remain scheduled.

    public static synchronized void clearHistory(
            Context context) {

        prefs(context)
                .edit()
                .remove(KEY_ITEMS)
                .apply();
    }
}
