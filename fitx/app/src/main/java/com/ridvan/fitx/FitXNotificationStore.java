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

    // =====================================
    // NOTIFICATION ITEM
    // =====================================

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

    // =====================================
    // ACCOUNT-SPECIFIC STORAGE
    // =====================================

    private static SharedPreferences prefs(
            Context context) {

        return UserStorage.getPreferences(
                context,
                PREFS_NAME
        );
    }

    private static JSONArray load(
            SharedPreferences preferences) {

        String json = preferences.getString(
                KEY_ITEMS,
                "[]"
        );

        try {

            return new JSONArray(json);

        } catch (JSONException ignored) {

            return new JSONArray();
        }
    }

    // =====================================
    // SAVE DELIVERED NOTIFICATION
    // =====================================

    public static synchronized void addDelivered(
            Context context,
            int type,
            long questDayMillis,
            String title,
            String message) {

        if (!AccountDeletionState
                .isCurrentAccountActive(context)) {

            return;
        }

        addDeliveredForUser(
                context,
                UserStorage.getCurrentUserId(),
                type,
                questDayMillis,
                title,
                message
        );
    }

    public static synchronized void addDeliveredForUser(
            Context context,
            String userUid,
            int type,
            long questDayMillis,
            String title,
            String message) {

        if (!AccountDeletionState.isAccountActive(
                context,
                userUid
        )) {

            return;
        }

        SharedPreferences preferences =
                UserStorage.getPreferencesForUser(
                        context,
                        PREFS_NAME,
                        userUid
                );

        JSONArray oldItems = load(preferences);

        // Prevent duplicate entries.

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

            fresh.put(
                    "questDayMillis",
                    questDayMillis
            );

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

        // Newest notification first.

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

        preferences.edit()

                .putString(
                        KEY_ITEMS,
                        updated.toString()
                )

                .commit();
    }

    // =====================================
    // READ NOTIFICATION HISTORY
    // =====================================

    public static synchronized List<Item> getAll(
            Context context) {

        List<Item> result = new ArrayList<>();

        if (!UserStorage.hasAuthenticatedUser()) {

            return result;
        }

        SharedPreferences preferences =
                prefs(context);

        JSONArray items = load(preferences);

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

    // =====================================
    // UNREAD NOTIFICATION COUNT
    // =====================================

    public static synchronized int getUnreadCount(
            Context context) {

        if (!UserStorage.hasAuthenticatedUser()) {

            return 0;
        }

        JSONArray items =
                load(prefs(context));

        int count = 0;

        for (int i = 0; i < items.length(); i++) {

            JSONObject item =
                    items.optJSONObject(i);

            if (item != null
                    && !item.optBoolean(
                    "read",
                    true
            )) {

                count++;
            }
        }

        return count;
    }

    // =====================================
    // MARK ALL NOTIFICATIONS AS READ
    // =====================================

    public static synchronized void markAllRead(
            Context context) {

        if (!AccountDeletionState
                .isCurrentAccountActive(context)) {

            return;
        }
        SharedPreferences preferences =
                prefs(context);

        JSONArray items =
                load(preferences);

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

            preferences.edit()

                    .putString(
                            KEY_ITEMS,
                            items.toString()
                    )

                    .apply();
        }
    }

    // =====================================
    // CLEAR ACCOUNT NOTIFICATION HISTORY
    // =====================================

    public static synchronized void clearHistory(
            Context context) {
        if (!AccountDeletionState
                .isCurrentAccountActive(context)) {

            return;
        }

        prefs(context)

                .edit()

                .remove(KEY_ITEMS)

                .apply();
    }
}