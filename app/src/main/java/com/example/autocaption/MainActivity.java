package com.example.autocaption;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.RectEvaluator;
import android.animation.ValueAnimator;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.BounceInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity {

    private static class SpanRule {
        int start;
        int end;
        boolean bold;
        boolean bg;
        Integer textColor;

        SpanRule(int start, int end, boolean bold, boolean bg, Integer textColor) {
            this.start = start;
            this.end = end;
            this.bold = bold;
            this.bg = bg;
            this.textColor = textColor;
        }
    }

    private VideoView videoView;
    private TextView tvCaption;
    private TextView tvTime;
    private View editorPanel;
    private View bottomBar;

    private View panelHighlight;
    private View panelColour;
    private View panelFont;
    private View panelAnimation;

    private Button btnMenuAnim;
    private Button btnMenuColour;
    private Button btnMenuFont;
    private Button btnMenuHighlight;

    private EditText etCaptionInput;
    private Button btnApplyCaption;
    private Button btnBold;
    private Button btnHighlight;
    private Button btnClearStyle;
    private Button btnEmoji;
    private Button btnPickVideo;
    private Button btnPlayPause;

    private float dX = 0f;
    private float dY = 0f;

    private boolean isEmojiOn = true;
    private String baseCaptionText = "aah ka din mere liye bahut jada acch h";
    private String currentAnim = "NONE";
    private Typeface currentFont = Typeface.DEFAULT;
    private final List<SpanRule> spanRules = new ArrayList<>();
    private ValueAnimator wipeAnimator;

    private final long captionStartMs = 0L;
    private final long captionEndMs = 30000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeUpdater = new Runnable() {
        @Override
        public void run() {
            if (videoView != null && tvTime != null && tvCaption != null) {
                long currentPos = videoView.getCurrentPosition();
                tvTime.setText(String.format("%.1fs", currentPos / 1000f));

                if (currentPos >= captionStartMs && currentPos <= captionEndMs) {
                    tvCaption.setVisibility(View.VISIBLE);
                    tvCaption.bringToFront();
                } else {
                    tvCaption.setVisibility(View.INVISIBLE);
                }
            }
            handler.postDelayed(this, 100);
        }
    };

    private final ActivityResultLauncher<String> pickVideoLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    loadVideo(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        videoView = findViewById(R.id.videoView);
        tvCaption = findViewById(R.id.tvCaption);
        tvTime = findViewById(R.id.tvTime);
        editorPanel = findViewById(R.id.editorPanel);
        bottomBar = findViewById(R.id.bottomBar);

        panelHighlight = findViewById(R.id.panelHighlight);
        panelColour = findViewById(R.id.panelColour);
        panelFont = findViewById(R.id.panelFont);
        panelAnimation = findViewById(R.id.panelAnimation);

        btnMenuAnim = findViewById(R.id.btnMenuAnim);
        btnMenuColour = findViewById(R.id.btnMenuColour);
        btnMenuFont = findViewById(R.id.btnMenuFont);
        btnMenuHighlight = findViewById(R.id.btnMenuHighlight);

        etCaptionInput = findViewById(R.id.etCaptionInput);
        btnApplyCaption = findViewById(R.id.btnApplyCaption);
        btnBold = findViewById(R.id.btnBold);
        btnHighlight = findViewById(R.id.btnHighlight);
        btnClearStyle = findViewById(R.id.btnClearStyle);
        btnEmoji = findViewById(R.id.btnEmoji);
        btnPickVideo = findViewById(R.id.btnPickVideo);
        btnPlayPause = findViewById(R.id.btnPlayPause);

        tvCaption.setTypeface(currentFont);
        bringControlsToFront();
        renderSpannedCaption();

        setupMainMenuButtons();

        btnApplyCaption.setOnClickListener(v -> {
            String entered = etCaptionInput.getText().toString();
            if (!entered.trim().isEmpty()) {
                baseCaptionText = entered;
                spanRules.clear();
                renderSpannedCaption();
                playSelectedAnimation();
            }
        });

        btnBold.setOnClickListener(v -> applyStyleToSelection(true, false, null));
        btnHighlight.setOnClickListener(v -> applyStyleToSelection(false, true, null));
        btnClearStyle.setOnClickListener(v -> {
            spanRules.clear();
            renderSpannedCaption();
            bringControlsToFront();
        });

        btnEmoji.setOnClickListener(v -> {
            isEmojiOn = !isEmojiOn;
            btnEmoji.setText(isEmojiOn ? "Emoji: On" : "Emoji: Off");
            renderSpannedCaption();
            playSelectedAnimation();
        });

        setupColorButtons();
        setupFontButtons();
        setupAnimationButtons();

        btnPickVideo.setOnClickListener(v -> pickVideoLauncher.launch("video/*"));

        btnPlayPause.setOnClickListener(v -> {
            if (videoView.isPlaying()) {
                videoView.pause();
                btnPlayPause.setText("Play");
            } else {
                videoView.start();
                btnPlayPause.setText("Pause");
                playSelectedAnimation();
            }
        });

        setupDraggableCaption();
        handler.post(timeUpdater);
    }

    private void setupMainMenuButtons() {
        btnMenuAnim.setOnClickListener(v -> toggleSubPanel(panelAnimation));
        btnMenuColour.setOnClickListener(v -> toggleSubPanel(panelColour));
        btnMenuFont.setOnClickListener(v -> toggleSubPanel(panelFont));
        btnMenuHighlight.setOnClickListener(v -> toggleSubPanel(panelHighlight));
    }

    private void toggleSubPanel(View targetPanel) {
        if (targetPanel == null) return;
        boolean willShow = targetPanel.getVisibility() != View.VISIBLE;

        if (panelAnimation != null) panelAnimation.setVisibility(View.GONE);
        if (panelColour != null) panelColour.setVisibility(View.GONE);
        if (panelFont != null) panelFont.setVisibility(View.GONE);
        if (panelHighlight != null) panelHighlight.setVisibility(View.GONE);

        if (willShow) {
            targetPanel.setVisibility(View.VISIBLE);
        }
        bringControlsToFront();
    }

    private void setupColorButtons() {
        bindColor(R.id.btnColorYellow, Color.parseColor("#FFFF00"));
        bindColor(R.id.btnColorCyan, Color.parseColor("#00FFFF"));
        bindColor(R.id.btnColorOrange, Color.parseColor("#FF8800"));
        bindColor(R.id.btnColorRed, Color.parseColor("#FF3B30"));
        bindColor(R.id.btnColorGreen, Color.parseColor("#34C759"));
        bindColor(R.id.btnColorPink, Color.parseColor("#FF2D87"));
        bindColor(R.id.btnColorBlue, Color.parseColor("#3898FF"));
        bindColor(R.id.btnColorPurple, Color.parseColor("#BF5AF2"));
        bindColor(R.id.btnColorWhite, Color.WHITE);
    }

    private void bindColor(int buttonId, int color) {
        Button btn = findViewById(buttonId);
        if (btn != null) {
            btn.setOnClickListener(v -> applyStyleToSelection(false, false, color));
        }
    }

    private void setupFontButtons() {
        bindFont(R.id.btnFontDefault, Typeface.DEFAULT);
        bindFont(R.id.btnFontSans, Typeface.SANS_SERIF);
        bindFont(R.id.btnFontSerif, Typeface.SERIF);
        bindFont(R.id.btnFontMono, Typeface.MONOSPACE);
    }

    private void bindFont(int buttonId, Typeface typeface) {
        Button btn = findViewById(buttonId);
        if (btn != null) {
            btn.setOnClickListener(v -> {
                currentFont = typeface;
                tvCaption.setTypeface(currentFont);
                renderSpannedCaption();
                bringControlsToFront();
            });
        }
    }

    private void setupAnimationButtons() {
        bindAnim(R.id.btnAnimNone, "NONE");
        bindAnim(R.id.btnAnimPop, "POP");
        bindAnim(R.id.btnAnimSlideUp, "SLIDE_UP");
        bindAnim(R.id.btnAnimSlideWipe, "SLIDE_WIPE");
        bindAnim(R.id.btnAnimSlideLeft, "SLIDE_LEFT");
        bindAnim(R.id.btnAnimSlideRight, "SLIDE_RIGHT");
        bindAnim(R.id.btnAnimFade, "FADE");
        bindAnim(R.id.btnAnimBounce, "BOUNCE");
        bindAnim(R.id.btnAnimShake, "SHAKE");
        bindAnim(R.id.btnAnimZoom, "ZOOM");
        bindAnim(R.id.btnAnimPulse, "PULSE");
    }

    private void bindAnim(int buttonId, String animName) {
        Button btn = findViewById(buttonId);
        if (btn != null) {
            btn.setOnClickListener(v -> {
                currentAnim = animName;
                playSelectedAnimation();
            });
        }
    }

    private void applyStyleToSelection(boolean bold, boolean bg, Integer color) {
        int start = etCaptionInput.getSelectionStart();
        int end = etCaptionInput.getSelectionEnd();
        int maxLen = baseCaptionText.length();

        if (start < 0 || end < 0 || start == end) {
            start = 0;
            end = maxLen;
        } else {
            if (start > end) {
                int temp = start;
                start = end;
                end = temp;
            }
            start = Math.max(0, Math.min(start, maxLen));
            end = Math.max(start, Math.min(end, maxLen));
        }

        spanRules.add(new SpanRule(start, end, bold, bg, color));
        renderSpannedCaption();
        bringControlsToFront();
    }

    private void renderSpannedCaption() {
        String suffix = isEmojiOn ? " 🔥" : "";
        SpannableStringBuilder ssb = new SpannableStringBuilder(baseCaptionText + suffix);
        int textLimit = baseCaptionText.length();

        for (SpanRule rule : spanRules) {
            int s = Math.max(0, Math.min(rule.start, textLimit));
            int e = Math.max(s, Math.min(rule.end, textLimit));
            if (s < e) {
                if (rule.bold) {
                    ssb.setSpan(new StyleSpan(Typeface.BOLD), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                if (rule.bg) {
                    ssb.setSpan(new BackgroundColorSpan(Color.parseColor("#DD000000")), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
                if (rule.textColor != null) {
                    ssb.setSpan(new ForegroundColorSpan(rule.textColor), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }

        tvCaption.setText(ssb);
    }

    private void playSelectedAnimation() {
        if (wipeAnimator != null) {
            wipeAnimator.cancel();
            wipeAnimator = null;
        }
        tvCaption.clearAnimation();
        tvCaption.setClipBounds(null);
        tvCaption.setAlpha(1f);
        tvCaption.setScaleX(1f);
        tvCaption.setScaleY(1f);
        tvCaption.setTranslationX(0f);

        switch (currentAnim) {
            case "POP":
                tvCaption.setScaleX(0.3f);
                tvCaption.setScaleY(0.3f);
                tvCaption.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setInterpolator(new OvershootInterpolator())
                        .setDuration(400)
                        .start();
                break;

            case "SLIDE_UP":
                tvCaption.setTranslationY(80f);
                tvCaption.setAlpha(0f);
                tvCaption.animate()
                        .translationY(0f)
                        .alpha(1f)
                        .setDuration(420)
                        .start();
                break;

            case "SLIDE_WIPE":
                tvCaption.post(() -> {
                    int width = tvCaption.getWidth();
                    int height = tvCaption.getHeight();
                    if (width > 0 && height > 0) {
                        Rect startRect = new Rect(0, 0, 0, height);
                        Rect endRect = new Rect(0, 0, width, height);
                        tvCaption.setClipBounds(startRect);
                        wipeAnimator = ValueAnimator.ofObject(new RectEvaluator(), startRect, endRect);
                        wipeAnimator.setDuration(550);
                        wipeAnimator.addUpdateListener(anim ->
                                tvCaption.setClipBounds((Rect) anim.getAnimatedValue()));
                        wipeAnimator.start();
                    }
                });
                break;

            case "SLIDE_LEFT":
                tvCaption.setTranslationX(160f);
                tvCaption.setAlpha(0f);
                tvCaption.animate()
                        .translationX(0f)
                        .alpha(1f)
                        .setDuration(420)
                        .start();
                break;

            case "SLIDE_RIGHT":
                tvCaption.setTranslationX(-160f);
                tvCaption.setAlpha(0f);
                tvCaption.animate()
                        .translationX(0f)
                        .alpha(1f)
                        .setDuration(420)
                        .start();
                break;

            case "FADE":
                tvCaption.setAlpha(0f);
                tvCaption.animate()
                        .alpha(1f)
                        .setDuration(600)
                        .start();
                break;

            case "BOUNCE":
                tvCaption.setTranslationY(-100f);
                tvCaption.animate()
                        .translationY(0f)
                        .setInterpolator(new BounceInterpolator())
                        .setDuration(650)
                        .start();
                break;

            case "SHAKE":
                ObjectAnimator s1 = ObjectAnimator.ofFloat(tvCaption, "translationX", 0f, -18f, 18f, -12f, 12f, -6f, 6f, 0f);
                s1.setDuration(480);
                s1.start();
                break;

            case "ZOOM":
                tvCaption.setScaleX(1.6f);
                tvCaption.setScaleY(1.6f);
                tvCaption.setAlpha(0f);
                tvCaption.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(450)
                        .start();
                break;

            case "PULSE":
                ObjectAnimator px = ObjectAnimator.ofFloat(tvCaption, "scaleX", 1f, 1.15f, 1f);
                ObjectAnimator py = ObjectAnimator.ofFloat(tvCaption, "scaleY", 1f, 1.15f, 1f);
                px.setRepeatCount(1);
                py.setRepeatCount(1);
                AnimatorSet set = new AnimatorSet();
                set.playTogether(px, py);
                set.setDuration(350);
                set.start();
                break;

            case "NONE":
            default:
                tvCaption.setTranslationY(0f);
                break;
        }
    }

    private void bringControlsToFront() {
        tvCaption.setTranslationZ(25f);
        tvCaption.bringToFront();
        if (editorPanel != null) {
            editorPanel.setTranslationZ(25f);
            editorPanel.bringToFront();
        }
        if (bottomBar != null) {
            bottomBar.setTranslationZ(25f);
            bottomBar.bringToFront();
        }
    }

    private void loadVideo(Uri uri) {
        videoView.setVideoURI(uri);
        videoView.seekTo(100);
        btnPlayPause.setText("Play");
        bringControlsToFront();
    }

    private void setupDraggableCaption() {
        tvCaption.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dX = view.getX() - event.getRawX();
                    dY = view.getY() - event.getRawY();
                    return true;

                case MotionEvent.ACTION_MOVE:
                    view.animate()
                            .x(event.getRawX() + dX)
                            .y(event.getRawY() + dY)
                            .setDuration(0)
                            .start();
                    return true;

                default:
                    return false;
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (wipeAnimator != null) {
            wipeAnimator.cancel();
        }
        handler.removeCallbacks(timeUpdater);
    }
}
