package com.example.autocaption;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class EffectCatalog {

    public static class VisualEffect {
        public final String id;
        public final String name;
        public final String category;
        public final float scaleX;
        public final float scaleY;
        public final float rotation;
        public final float alpha;
        public final float transX;
        public final float transY;
        public final Integer tintColor;
        public final long durationMs;

        public VisualEffect(
                String id,
                String name,
                String category,
                float scaleX,
                float scaleY,
                float rotation,
                float alpha,
                float transX,
                float transY,
                Integer tintColor,
                long durationMs
        ) {
            this.id = id;
            this.name = name;
            this.category = category;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.rotation = rotation;
            this.alpha = alpha;
            this.transX = transX;
            this.transY = transY;
            this.tintColor = tintColor;
            this.durationMs = durationMs;
        }
    }

    private static final List<VisualEffect> ALL_EFFECTS = buildEffects();

    private static List<VisualEffect> buildEffects() {
        List<VisualEffect> list = new ArrayList<>();
        String[] categories = {"MOTION", "SHAKE", "ZOOM", "GLOW", "RETRO", "BEAT"};
        String[] prefixes = {
                "Snap", "Pulse", "Quake", "Drift", "Flash", "Vibe",
                "Turbo", "Echo", "Prism", "Wave", "Flicker", "Orbit",
                "Spark", "Boom", "Glitch", "Zoomer", "Swirl", "Bounce"
        };

        int counter = 1;
        for (String cat : categories) {
            for (String pref : prefixes) {
                int idx = counter;
                String name = pref + " " + cat.charAt(0) + cat.substring(1).toLowerCase() + " #" + idx;
                float sx = 1f + ((idx % 4) * 0.06f);
                float sy = 1f + (((idx + 1) % 4) * 0.06f);
                float rot = ((idx % 2 == 0) ? 1f : -1f) * (2f + (idx % 9));
                float alpha = (idx % 5 == 0) ? 0.72f : 1f;
                float tx = ((idx % 3) - 1) * 14f;
                float ty = (((idx + 1) % 3) - 1) * 14f;
                long dur = 260L + ((idx % 6) * 70L);

                list.add(new VisualEffect(
                        "fx_" + idx,
                        name,
                        cat,
                        sx,
                        sy,
                        rot,
                        alpha,
                        tx,
                        ty,
                        null,
                        dur
                ));
                counter++;
            }
        }
        return Collections.unmodifiableList(list);
    }

    public static List<VisualEffect> getAllEffects() {
        return ALL_EFFECTS;
    }

    public static VisualEffect findById(String id) {
        if (id == null) return ALL_EFFECTS.get(0);
        for (VisualEffect fx : ALL_EFFECTS) {
            if (fx.id.equals(id)) {
                return fx;
            }
        }
        return ALL_EFFECTS.get(0);
    }
}
