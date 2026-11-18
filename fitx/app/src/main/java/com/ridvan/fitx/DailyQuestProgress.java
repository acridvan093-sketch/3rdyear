
package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class DailyQuestProgress {

    public static final int QUEST_REWARD_XP = 25;

    private static final String PREFS_NAME =
            "fitx_daily_quest";

    private static final String KEY_COMPLETION_DATE =
            "completion_date";

    private static final String KEY_TOTAL_XP =
            "total_xp";

    private DailyQuestProgress() {
    }

    private static String today() {
        return new SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
        ).format(new Date());
    }

    public static boolean isCompletedToday(
            Context context) {

        SharedPreferences prefs =
                context.getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
                );

        return today().equals(
                prefs.getString(
                        KEY_COMPLETION_DATE,
                        ""
                )
        );
    }

    // Returns the XP earned by this completion.
    // Repeating the quest on the same day
    // does not award XP a second time.
    public static int completeQuest(
            Context context) {

        SharedPreferences prefs =
                context.getSharedPreferences(
                        PREFS_NAME,
                        Context.MODE_PRIVATE
                );

        if (isCompletedToday(context)) {
            return 0;
        }

        int newTotal =
                prefs.getInt(KEY_TOTAL_XP, 0)
                        + QUEST_REWARD_XP;

        prefs.edit()
                .putString(
                        KEY_COMPLETION_DATE,
                        today()
                )
                .putInt(
                        KEY_TOTAL_XP,
                        newTotal
                )
                .apply();

        return QUEST_REWARD_XP;
    }

    public static int getTotalXp(Context context) {

        return context.getSharedPreferences(
                PREFS_NAME,
                Context.MODE_PRIVATE
        ).getInt(KEY_TOTAL_XP, 0);
    }
}
