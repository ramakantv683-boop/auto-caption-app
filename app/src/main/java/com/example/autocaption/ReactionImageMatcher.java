package com.example.autocaption;

import android.net.Uri;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ReactionImageMatcher {

    public enum Mood {
        HAPPY,
        LAUGH,
        SAD,
        LOVE,
        NIGHT,
        ENERGETIC,
        GENERAL
    }

    public static final class ReactionPhoto {
        public final Uri uri;
        public final String label;
        public final Mood mood;

        public ReactionPhoto(Uri uri, String label, Mood mood) {
            this.uri = uri;
            this.label = label;
            this.mood = mood;
        }
    }

    private ReactionImageMatcher() {}

    public static Mood detectMoodFromText(String text) {
        if (text == null || text.trim().isEmpty()) {
            return Mood.GENERAL;
        }
        String lower = text.toLowerCase(Locale.ROOT);

        if (containsAny(lower,
                "has", "hasti", "haste", "laugh", "lol", "haha", "funny", "joke", "mazak", "मजाक", "हँस")) {
            return Mood.LAUGH;
        }
        if (containsAny(lower,
                "happy", "khush", "smile", "achhi", "achha", "acch", "mast", "best", "great", "खुश", "अच्छ")) {
            return Mood.HAPPY;
        }
        if (containsAny(lower,
                "sad", "khamoshi", "badnam", "rona", "roti", "dukhi", "dard", "cry", "alone", "akela", "खामोशी", "दर्द", "उदास")) {
            return Mood.SAD;
        }
        if (containsAny(lower,
                "love", "pyaar", "dil", "heart", "miss", "yaad", "care", "jaan", "प्यार", "दिल", "याद")) {
            return Mood.LOVE;
        }
        if (containsAny(lower,
                "night", "raat", "neend", "sleep", "sojao", "moon", "chaand", "calm", "shaant", "रात", "नींद")) {
            return Mood.NIGHT;
        }
        if (containsAny(lower,
                "fire", "goal", "mehnat", "focus", "sapna", "power", "energy", "josh", "मेहनत", "सपना")) {
            return Mood.ENERGETIC;
        }
        return Mood.GENERAL;
    }

    public static Mood detectMoodFromLabel(String label) {
        Mood detected = detectMoodFromText(label);
        return detected != Mood.GENERAL ? detected : Mood.GENERAL;
    }

    public static ReactionPhoto pickBestPhoto(List<ReactionPhoto> photos, String spokenText, int fallbackIndex) {
        if (photos == null || photos.isEmpty()) {
            return null;
        }

        Mood targetMood = detectMoodFromText(spokenText);

        // 1. Exact mood match
        List<ReactionPhoto> exactMatches = new ArrayList<>();
        for (ReactionPhoto p : photos) {
            if (p.mood == targetMood) {
                exactMatches.add(p);
            }
        }
        if (!exactMatches.isEmpty()) {
            int idx = Math.abs(fallbackIndex) % exactMatches.size();
            return exactMatches.get(idx);
        }

        // 2. HAPPY <-> LAUGH fallback
        if (targetMood == Mood.LAUGH || targetMood == Mood.HAPPY) {
            Mood alt = (targetMood == Mood.LAUGH) ? Mood.HAPPY : Mood.LAUGH;
            for (ReactionPhoto p : photos) {
                if (p.mood == alt) {
                    return p;
                }
            }
        }

        // 3. SAD <-> NIGHT fallback
        if (targetMood == Mood.SAD || targetMood == Mood.NIGHT) {
            Mood alt = (targetMood == Mood.SAD) ? Mood.NIGHT : Mood.SAD;
            for (ReactionPhoto p : photos) {
                if (p.mood == alt) {
                    return p;
                }
            }
        }

        // 4. General fallback
        int safeIdx = Math.abs(fallbackIndex) % photos.size();
        return photos.get(safeIdx);
    }

    private static boolean containsAny(String source, String... tokens) {
        for (String token : tokens) {
            if (source.contains(token)) {
                return true;
            }
        }
        return false;
    }
}
