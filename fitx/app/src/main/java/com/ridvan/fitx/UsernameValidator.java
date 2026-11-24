
package com.ridvan.fitx;

import java.util.Locale;

public final class UsernameValidator {

    public static final int MIN_LENGTH = 3;
    public static final int MAX_LENGTH = 20;

    // Initial moderation dictionary.
    // Extend this list as necessary.

    private static final String[] BLOCKED_WORDS = {
            "fuck",
            "motherfucker",
            "shit",
            "bitch",
            "bastard",
            "asshole",
            "dickhead",
            "cunt",
            "whore",
            "slut",
            "porn",
            "hentai",
            "rapist",
            "nigger",
            "nigga",
            "faggot"
    };

    // Short words are checked separately to reduce
    // false positives in ordinary usernames.

    private static final String[] BLOCKED_SHORT_WORDS = {
            "dick",
            "cock",
            "pussy",
            "sex",
            "penis",
            "vagina",
            "nude",
            "boobs",
            "tits",
            "ass"
    };

    private static final String[] RESERVED_PREFIXES = {
            "fitx",
            "admin",
            "administrator",
            "moderator",
            "official",
            "support",
            "superadmin",
            "developer",
            "system"
    };

    private UsernameValidator() {
    }

    // =====================================
    // MAIN VALIDATION
    // =====================================

    // Returns null when valid.
    // Otherwise returns the validation error.

    public static String validate(String username) {

        if (username == null || username.isEmpty()) {
            return "Please enter a username.";
        }

        if (username.length() < MIN_LENGTH) {
            return "Username must contain at least "
                    + MIN_LENGTH + " characters.";
        }

        if (username.length() > MAX_LENGTH) {
            return "Username cannot exceed "
                    + MAX_LENGTH + " characters.";
        }

        if (!username.matches("[A-Za-z0-9_]+")) {
            return "Use only letters, numbers and underscores.";
        }

        // Prevent names consisting entirely
        // of numbers or underscores.

        if (!username.matches(".*[A-Za-z].*")) {
            return "Username must contain at least one letter.";
        }

        String lower =
                username.toLowerCase(Locale.ROOT);

        String normalized =
                normalize(lower);

        if (isReserved(lower, normalized)) {
            return "This username is reserved. Choose another.";
        }

        if (containsInappropriateContent(
                lower, normalized)) {

            return "This username contains inappropriate content.";
        }

        return null;
    }

    // =====================================
    // BOOLEAN VALIDATION
    // =====================================

    public static boolean isValid(String username) {

        return validate(username) == null;
    }

    // =====================================
    // NORMALIZE DISGUISED SPELLINGS
    // =====================================

    private static String normalize(String username) {

        return username
                .toLowerCase(Locale.ROOT)
                .replace("_", "")
                .replace('0', 'o')
                .replace('1', 'i')
                .replace('3', 'e')
                .replace('4', 'a')
                .replace('5', 's')
                .replace('7', 't')
                .replace('8', 'b');
    }

    private static String collapseRepeatedLetters(
            String value) {

        return value.replaceAll(
                "([a-z])\\1+",
                "$1"
        );
    }

    // =====================================
    // RESERVED USERNAMES
    // =====================================

    private static boolean isReserved(
            String raw,
            String normalized) {

        String compact = raw.replace("_", "");

        for (String reserved : RESERVED_PREFIXES) {

            if (compact.startsWith(reserved)
                    || normalized.startsWith(reserved)) {

                return true;
            }
        }

        return false;
    }

    // =====================================
    // CONTENT MODERATION
    // =====================================

    private static boolean containsInappropriateContent(
            String raw,
            String normalized) {

        String collapsed =
                collapseRepeatedLetters(normalized);

        for (String word : BLOCKED_WORDS) {

            if (raw.contains(word)
                    || normalized.contains(word)
                    || collapsed.contains(
                    collapseRepeatedLetters(word))) {

                return true;
            }
        }

        // Check shorter terms as complete tokens
        // rather than blocking every substring.

        String[] parts = raw.split("_+");

        for (String word : BLOCKED_SHORT_WORDS) {

            // Handles names such as prohibited
            // words followed by numeric suffixes.

            String rawWithoutEdgeNumbers =
                    raw.replace("_", "")
                            .replaceAll(
                                    "^[0-9]+|[0-9]+$",
                                    ""
                            );

            if (normalized.equals(word)
                    || rawWithoutEdgeNumbers.equals(word)) {

                return true;
            }

            for (String part : parts) {

                String cleanPart =
                        part.replaceAll(
                                "^[0-9]+|[0-9]+$",
                                ""
                        );

                if (cleanPart.equals(word)
                        || normalize(part).equals(word)
                        || normalize(cleanPart).equals(word)) {

                    return true;
                }
            }
        }

        return false;
    }
}
