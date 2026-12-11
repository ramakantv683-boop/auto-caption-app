package com.example.autocaption;

import android.graphics.PointF;
import android.view.View;
import android.view.ViewGroup;

import java.util.HashMap;
import java.util.Map;

public final class TypographyPlacementController {

    public static final class CustomPosition {
        public final float x;
        public final float y;

        public CustomPosition(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    private final Map<String, CustomPosition> segmentPositions = new HashMap<>();
    private CustomPosition globalCaptionPosition = null;
    private CustomPosition reactionImagePosition = null;

    public void saveGlobalCaptionPosition(float x, float y) {
        this.globalCaptionPosition = new CustomPosition(x, y);
    }

    public CustomPosition getGlobalCaptionPosition() {
        return globalCaptionPosition;
    }

    public void clearGlobalCaptionPosition() {
        this.globalCaptionPosition = null;
    }

    public void saveSegmentPosition(String key, float x, float y) {
        if (key != null && !key.trim().isEmpty()) {
            segmentPositions.put(key, new CustomPosition(x, y));
        }
    }

    public CustomPosition getSegmentPosition(String key) {
        if (key == null) return null;
        return segmentPositions.get(key);
    }

    public void saveReactionImagePosition(float x, float y) {
        this.reactionImagePosition = new CustomPosition(x, y);
    }

    public CustomPosition getReactionImagePosition() {
        return reactionImagePosition;
    }

    public void clearReactionImagePosition() {
        this.reactionImagePosition = null;
    }

    public PointF computePresetPosition(
            ViewGroup parent,
            View target,
            TypographyStyleCatalog.PlacementHint hint,
            int marginPx
    ) {
        int parentW = parent.getWidth();
        int parentH = parent.getHeight();
        int viewW = target.getWidth();
        int viewH = target.getHeight();

        if (parentW <= 0 || parentH <= 0) {
            return new PointF(target.getX(), target.getY());
        }

        float centerX = Math.max(marginPx, (parentW - viewW) / 2f);
        float centerY = Math.max(marginPx, (parentH - viewH) / 2f);

        TypographyStyleCatalog.PlacementHint safeHint =
                (hint == null) ? TypographyStyleCatalog.PlacementHint.CENTER : hint;

        switch (safeHint) {
            case TOP:
                return new PointF(centerX, Math.max(marginPx * 2f, parentH * 0.16f));
            case BOTTOM:
                return new PointF(
                        centerX,
                        Math.min(parentH - viewH - marginPx * 4f, parentH * 0.66f)
                );
            case LEFT_SIDE:
                return new PointF(marginPx * 1.2f, centerY);
            case RIGHT_SIDE:
            case SPLIT_SCATTER:
                return new PointF(Math.max(marginPx, parentW - viewW - marginPx * 1.2f), centerY);
            case CENTER:
            default:
                return new PointF(centerX, centerY);
        }
    }

    public void applyPosition(ViewGroup parent, View target, PointF pos, int marginPx) {
        if (parent == null || target == null || pos == null) return;
        int parentW = parent.getWidth();
        int parentH = parent.getHeight();
        int viewW = target.getWidth();
        int viewH = target.getHeight();

        float clampedX = pos.x;
        float clampedY = pos.y;

        if (parentW > 0 && viewW > 0) {
            float maxX = Math.max(marginPx, parentW - viewW - marginPx);
            clampedX = Math.max(marginPx, Math.min(clampedX, maxX));
        }
        if (parentH > 0 && viewH > 0) {
            float maxY = Math.max(marginPx, parentH - viewH - marginPx);
            clampedY = Math.max(marginPx, Math.min(clampedY, maxY));
        }

        target.animate()
                .x(clampedX)
                .y(clampedY)
                .setDuration(140)
                .start();
    }
}
