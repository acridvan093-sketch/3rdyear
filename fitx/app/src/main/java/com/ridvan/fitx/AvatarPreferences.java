
package com.ridvan.fitx;

import android.content.Context;
import android.content.SharedPreferences;

public final class AvatarPreferences {

    private static final String PREF_NAME = "fitx_profile";
    private static final String KEY_AVATAR = "leaderboard_avatar";

    public static final String DEFAULT_AVATAR = "avatar_01";

    private static final String[] AVATAR_IDS = {
            "avatar_01",
            "avatar_02",
            "avatar_03",
            "avatar_04",
            "avatar_05",
            "avatar_06",
            "avatar_07",
            "avatar_08"
    };

    private static final String[] AVATAR_NAMES = {
            "Athlete",
            "Phantom",
            "Ninja",
            "Cyber",
            "Guardian",
            "Warrior",
            "Boxer",
            "Astronaut"
    };

    private static final int[] AVATAR_DRAWABLES = {
            R.drawable.ic_fitx_avatar_01,
            R.drawable.ic_fitx_avatar_02,
            R.drawable.ic_fitx_avatar_03,
            R.drawable.ic_fitx_avatar_04,
            R.drawable.ic_fitx_avatar_05,
            R.drawable.ic_fitx_avatar_06,
            R.drawable.ic_fitx_avatar_07,
            R.drawable.ic_fitx_avatar_08
    };

    private AvatarPreferences() {
    }

    private static SharedPreferences getPreferences(
            Context context) {

        return context.getSharedPreferences(
                PREF_NAME,
                Context.MODE_PRIVATE
        );
    }

    public static String[] getAvatarIds() {
        return AVATAR_IDS.clone();
    }

    public static int getAvatarCount() {
        return AVATAR_IDS.length;
    }

    private static int getAvatarIndex(String avatarId) {

        for (int i = 0; i < AVATAR_IDS.length; i++) {

            if (AVATAR_IDS[i].equals(avatarId)) {
                return i;
            }
        }

        return -1;
    }

    public static boolean isValidAvatar(String avatarId) {
        return getAvatarIndex(avatarId) >= 0;
    }

    public static String getSelectedAvatarId(Context context) {

        String avatarId = getPreferences(context)
                .getString(KEY_AVATAR, DEFAULT_AVATAR);

        return isValidAvatar(avatarId)
                ? avatarId
                : DEFAULT_AVATAR;
    }

    public static boolean setSelectedAvatarId(
            Context context,
            String avatarId) {

        if (!isValidAvatar(avatarId)) {
            return false;
        }

        getPreferences(context)
                .edit()
                .putString(KEY_AVATAR, avatarId)
                .apply();

        return true;
    }

    public static int getDrawableResId(String avatarId) {

        int index = getAvatarIndex(avatarId);

        return AVATAR_DRAWABLES[
                index >= 0 ? index : 0
                ];
    }

    public static String getAvatarName(String avatarId) {

        int index = getAvatarIndex(avatarId);

        return AVATAR_NAMES[
                index >= 0 ? index : 0
                ];
    }

    public static int getSelectedAvatarDrawable(
            Context context) {

        return getDrawableResId(
                getSelectedAvatarId(context)
        );
    }
}
