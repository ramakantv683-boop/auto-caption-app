package com.example.autocaption;

import android.graphics.Color;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class TypographyStyleCatalog {

    public enum PlacementHint {
        CENTER,
        TOP,
        BOTTOM,
        LEFT_SIDE,
        RIGHT_SIDE,
        SPLIT_SCATTER
    }

    public static final class TemplateBox {
        public final String id;
        public final String title;
        public final String moodTag;
        public final PlacementHint placementHint;
        public final int baseTextColor;
        public final int accentTextColor;
        public final Integer boxBgColor;
        public final Integer glowColor;
        public final float glowRadius;
        public final boolean bold;
        public final boolean italic;
        public final String defaultEntryAnim;
        public final String defaultActiveAnim;
        public final String defaultExitAnim;

        public TemplateBox(
                String id,
                String title,
                String moodTag,
                PlacementHint placementHint,
                int baseTextColor,
                int accentTextColor,
                Integer boxBgColor,
                Integer glowColor,
                float glowRadius,
                boolean bold,
                boolean italic,
                String defaultEntryAnim,
                String defaultActiveAnim,
                String defaultExitAnim
        ) {
            this.id = id;
            this.title = title;
            this.moodTag = moodTag;
            this.placementHint = placementHint;
            this.baseTextColor = baseTextColor;
            this.accentTextColor = accentTextColor;
            this.boxBgColor = boxBgColor;
            this.glowColor = glowColor;
            this.glowRadius = glowRadius;
            this.bold = bold;
            this.italic = italic;
            this.defaultEntryAnim = defaultEntryAnim;
            this.defaultActiveAnim = defaultActiveAnim;
            this.defaultExitAnim = defaultExitAnim;
        }
    }

    private static final List<String> ALL_ANIMATIONS = buildAnimations();
    private static final List<TemplateBox> ALL_TEMPLATES = buildTemplates();

    private TypographyStyleCatalog() {}

    private static List<String> buildAnimations() {
        List<String> list = new ArrayList<>();
        // Entry
        list.add("POP_IN");
        list.add("SLIDE_UP");
        list.add("SLIDE_DOWN");
        list.add("SLIDE_LEFT");
        list.add("SLIDE_RIGHT");
        list.add("WIPE_REVEAL");
        list.add("ZOOM_IN");
        list.add("ZOOM_OUT");
        list.add("FADE_IN");
        list.add("DROP_BOUNCE");
        list.add("TILT_SWING");
        // Emphasis / Active
        list.add("PULSE_BEAT");
        list.add("SHAKE_HIT");
        list.add("FLOAT_SWAY");
        list.add("HIGHLIGHT_FLASH");
        // Exit
        list.add("FADE_OUT");
        list.add("SLIDE_OUT");
        list.add("SHRINK_OUT");
        return Collections.unmodifiableList(list);
    }

    private static List<TemplateBox> buildTemplates() {
        List<TemplateBox> list = new ArrayList<>();

        list.add(new TemplateBox(
                "happy_smile",
                "Happy Smile Box",
                "HAPPY",
                PlacementHint.RIGHT_SIDE,
                Color.parseColor("#2B1810"),
                Color.parseColor("#E11D48"),
                Color.parseColor("#FDE6C4"),
                Color.parseColor("#FBBF24"),
                10f,
                true,
                false,
                "POP_IN",
                "PULSE_BEAT",
                "FADE_OUT"
        ));

        list.add(new TemplateBox(
                "laugh_out_loud",
                "Laugh Out Loud Box",
                "LAUGH",
                PlacementHint.LEFT_SIDE,
                Color.parseColor("#111111"),
                Color.parseColor("#DC2626"),
                Color.parseColor("#FACC15"),
                Color.parseColor("#FACC15"),
                14f,
                true,
                true,
                "DROP_BOUNCE",
                "SHAKE_HIT",
                "SHRINK_OUT"
        ));

        list.add(new TemplateBox(
                "side_scatter",
                "Side Scatter Box",
                "SCATTER",
                PlacementHint.SPLIT_SCATTER,
                Color.WHITE,
                Color.parseColor("#38BDF8"),
                Color.parseColor("#B30B0A10"),
                Color.parseColor("#38BDF8"),
                12f,
                true,
                false,
                "SLIDE_LEFT",
                "FLOAT_SWAY",
                "SLIDE_OUT"
        ));

        list.add(new TemplateBox(
                "comic_pop",
                "Comic Pop Box",
                "COMIC",
                PlacementHint.TOP,
                Color.WHITE,
                Color.parseColor("#FF2D87"),
                Color.parseColor("#CC14121E"),
                Color.parseColor("#FF2D87"),
                16f,
                true,
                true,
                "ZOOM_IN",
                "HIGHLIGHT_FLASH",
                "SHRINK_OUT"
        ));

        list.add(new TemplateBox(
                "emotional_night",
                "Emotional Night Box",
                "NIGHT",
                PlacementHint.BOTTOM,
                Color.parseColor("#E2E8F0"),
                Color.parseColor("#00FFFF"),
                Color.parseColor("#CC091326"),
                Color.parseColor("#00FFFF"),
                18f,
                true,
                false,
                "FADE_IN",
                "FLOAT_SWAY",
                "FADE_OUT"
        ));

        list.add(new TemplateBox(
                "heartfelt_love",
                "Heartfelt Love Box",
                "LOVE",
                PlacementHint.CENTER,
                Color.parseColor("#FFF1F2"),
                Color.parseColor("#FB7185"),
                Color.parseColor("#B32A0A18"),
                Color.parseColor("#FB7185"),
                16f,
                true,
                true,
                "SLIDE_UP",
                "PULSE_BEAT",
                "FADE_OUT"
        ));

        list.add(new TemplateBox(
                "sad_khamoshi",
                "Sad & Khamoshi Box",
                "SAD",
                PlacementHint.BOTTOM,
                Color.parseColor("#CBD5E1"),
                Color.parseColor("#93C5FD"),
                Color.parseColor("#CC111827"),
                Color.parseColor("#60A5FA"),
                12f,
                false,
                true,
                "FADE_IN",
                "FLOAT_SWAY",
                "FADE_OUT"
        ));

        list.add(new TemplateBox(
                "punchline_spotlight",
                "Punchline Spotlight Box",
                "PUNCH",
                PlacementHint.CENTER,
                Color.WHITE,
                Color.parseColor("#FFD60A"),
                Color.parseColor("#CC0B0A10"),
                Color.parseColor("#FFD60A"),
                18f,
                true,
                false,
                "ZOOM_OUT",
                "SHAKE_HIT",
                "SLIDE_OUT"
        ));

        list.add(new TemplateBox(
                "minimal_clean",
                "Minimal Clean Box",
                "MINIMAL",
                PlacementHint.BOTTOM,
                Color.WHITE,
                Color.parseColor("#FDE047"),
                null,
                Color.BLACK,
                6f,
                true,
                false,
                "WIPE_REVEAL",
                "HIGHLIGHT_FLASH",
                "FADE_OUT"
        ));

        list.add(new TemplateBox(
                "quote_card_split",
                "Quote Card Split Box",
                "QUOTE",
                PlacementHint.TOP,
                Color.WHITE,
                Color.parseColor("#C084FC"),
                Color.parseColor("#CC18122B"),
                Color.parseColor("#A855F7"),
                14f,
                true,
                true,
                "TILT_SWING",
                "PULSE_BEAT",
                "SLIDE_OUT"
        ));

        return Collections.unmodifiableList(list);
    }

    public static List<String> getAllAnimations() {
        return ALL_ANIMATIONS;
    }

    public static List<TemplateBox> getAllTemplates() {
        return ALL_TEMPLATES;
    }
}
