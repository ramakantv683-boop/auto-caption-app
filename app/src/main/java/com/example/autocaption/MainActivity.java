package com.example.autocaption;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.RectEvaluator;
import android.animation.ValueAnimator;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.PointF;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.BounceInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private static class CharStyle {
        boolean bold;
        boolean bg;
        Integer color;
    }

    private static class CaptionSegment {
        final String id;
        String text;
        String sentenceContext;
        long startMs;
        long endMs;

        CaptionSegment(String id, String text, String sentenceContext, long startMs, long endMs) {
            this.id = id;
            this.text = text;
            this.sentenceContext = sentenceContext;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    private ViewGroup rootCanvas;
    private VideoView videoView;
    private ImageView ivReactionPhoto;
    private TextView tvCaption;
    private TextView tvTime;
    private TextView tvSelectionStatus;
    private TextView tvVoiceHint;
    private TextView tvTimelineSummary;
    private TextView tvActiveTemplateBadge;
    private TextView tvIconLangLabel;
    private TextView tvIconEmojiLabel;
    private TextView tvSheetSpokenLang;
    private TextView tvSheetTranslateMode;
    private TextView tvCardEmojiStatus;
    private TextView tvCardGranularity;
    private LinearLayout timelineListContainer;
    private LinearLayout timelineBlocksRow;
    private LinearLayout templateGridContainer;

    private View editorPanel;
    private View bottomBar;
    private View panelAiCaptionsSheet;
    private View panelCaptionInput;
    private View panelHighlight;
    private View panelColour;
    private View panelFont;
    private View panelAnimation;
    private View panelTemplate;

    private View iconPickVideo;
    private View iconPhotos;
    private View iconCaptionText;
    private View iconAutoCaption;
    private View iconVoiceMic;
    private View iconLang;
    private View iconHighlight;
    private View iconColour;
    private View iconFont;
    private View iconAnim;
    private View iconEmoji;
    private View iconTemplate;

    private View activeDockIcon = null;

    private EditText etCaptionInput;
    private EditText etStyleText;
    private EditText etStartSec;
    private EditText etEndSec;
    private Button btnApplyCaption;
    private Button btnAddTimelineLine;
    private Button btnSelectWord;
    private Button btnSelectAll;
    private Button btnClearSel;
    private Button btnBold;
    private Button btnHighlight;
    private Button btnClearStyle;
    private Button btnAddFont;
    private Button btnExportCaption;
    private Button btnCloseAiSheet;
    private Button btnRunAiRecognize;
    private ImageButton btnPlayPause;

    private float capDX = 0f;
    private float capDY = 0f;
    private float imgDX = 0f;
    private float imgDY = 0f;

    private boolean isEmojiOn = true;
    private int langModeIndex = 0; // 0 = HINGLISH, 1 = HINDI, 2 = EN
    private int translateModeIndex = 0; // 0 = OFF, 1 = HINGLISH, 2 = HINDI, 3 = EN
    private String activeCategoryTab = "ALL";
    private String splitMode = "LINE_BY_LINE"; // LINE_BY_LINE or WORD_BY_WORD

    private TypographyStyleCatalog.TemplateBox activeBox =
            TypographyStyleCatalog.getAllTemplates().get(0);
    private String currentAnim = activeBox.defaultEntryAnim;
    private int activeBaseColor = activeBox.baseTextColor;
    private Integer activeFocusColor = activeBox.accentTextColor;
    private Integer activeBoxBg = activeBox.boxBgColor;
    private Integer activeGlowColor = activeBox.glowColor;
    private float activeGlowRadius = activeBox.glowRadius;
    private boolean activeBoldAll = activeBox.bold;
    private boolean activeItalic = activeBox.italic;

    private boolean isSyncingText = false;
    private boolean isGeneratingAutoCc = false;
    private Uri selectedVideoUri = null;
    private long videoDurationMs = 0L;
    private String baseCaptionText = "";
    private String currentEmojiContext = "";
    private Typeface currentFont = Typeface.DEFAULT;

    private final TypographyPlacementController placementController = new TypographyPlacementController();
    private final List<CharStyle> charStyles = new ArrayList<>();
    private final List<CaptionSegment> captionSegments = new ArrayList<>();
    private final List<GroqTranscriber.SegmentResult> lastRawSegments = new ArrayList<>();
    private final List<ReactionImageMatcher.ReactionPhoto> reactionPhotos = new ArrayList<>();
    private CaptionSegment activeSegment = null;
    private ValueAnimator wipeAnimator;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeUpdater = new Runnable() {
        @Override
        public void run() {
            if (videoView != null && tvTime != null && tvCaption != null) {
                long currentPos = Math.max(0L, videoView.getCurrentPosition());
                long dur = Math.max(videoDurationMs, Math.max(0L, videoView.getDuration()));
                tvTime.setText(formatClock(currentPos) + "/" + formatClock(dur));
                syncTypographyWithTime(currentPos);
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

    private final ActivityResultLauncher<String> pickPhotosLauncher =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), uris -> {
                if (uris != null && !uris.isEmpty()) {
                    reactionPhotos.clear();
                    for (Uri u : uris) {
                        String label = queryDisplayName(u);
                        ReactionImageMatcher.Mood mood = ReactionImageMatcher.detectMoodFromLabel(label);
                        reactionPhotos.add(new ReactionImageMatcher.ReactionPhoto(u, label, mood));
                    }
                    updateBadgeLabels();
                    if (!reactionPhotos.isEmpty()) {
                        showReactionPhoto(reactionPhotos.get(0));
                        Toast.makeText(
                                this,
                                reactionPhotos.size() + " reaction photos load ho gayi!",
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
            });

    private final ActivityResultLauncher<String[]> pickFontLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    loadCustomFontFromUri(uri);
                }
            });

    private final ActivityResultLauncher<Intent> voiceInputLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    ArrayList<String> matches = result.getData()
                            .getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (matches != null && !matches.isEmpty()) {
                        String spokenText = matches.get(0).trim();
                        if (!spokenText.isEmpty()) {
                            currentEmojiContext = spokenText;
                            setBothTextInputs(spokenText);
                            applyActiveBoxStyleToText(baseCaptionText);
                            renderSpannedCaption();
                            syncReactionPhotoForText(spokenText, 0);
                            applyPlacementForSegment(null);
                            tvCaption.setVisibility(View.VISIBLE);
                            bringControlsToFront();
                            playSelectedAnimation();
                            Toast.makeText(this, "Caption generate ho gaya!", Toast.LENGTH_SHORT).show();
                        }
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        bindViews();
        setupVideoListeners();

        tvCaption.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        tvCaption.setVisibility(View.INVISIBLE);
        tvCaption.setText("");
        if (ivReactionPhoto != null) {
            ivReactionPhoto.setVisibility(View.GONE);
        }

        updateLanguageLabels();
        updateSheetLabels();
        updateBadgeLabels();
        bringControlsToFront();
        renderTemplateGrid();

        setupDockIcons();
        setupAiSheetControls();
        setupCategoryAndAnimationButtons();
        setupSelectionButtons();
        setupExportButton();

        TextWatcher sharedWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (isSyncingText) return;
                isSyncingText = true;
                String newText = s.toString();
                baseCaptionText = newText;
                if (currentEmojiContext.isEmpty()) {
                    currentEmojiContext = newText;
                }
                if (etCaptionInput != null && !newText.equals(etCaptionInput.getText().toString())) {
                    etCaptionInput.setText(newText);
                }
                if (etStyleText != null && !newText.equals(etStyleText.getText().toString())) {
                    etStyleText.setText(newText);
                }
                isSyncingText = false;
                syncCharStylesLength(baseCaptionText.length());
                if (!baseCaptionText.trim().isEmpty()) {
                    tvCaption.setVisibility(View.VISIBLE);
                    renderSpannedCaption();
                    syncReactionPhotoForText(baseCaptionText, 0);
                    bringControlsToFront();
                } else {
                    tvCaption.setVisibility(View.INVISIBLE);
                }
                updateSelectionStatus();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        };

        etCaptionInput.addTextChangedListener(sharedWatcher);
        if (etStyleText != null) {
            etStyleText.addTextChangedListener(sharedWatcher);
            etStyleText.setOnClickListener(v -> updateSelectionStatus());
        }

        btnApplyCaption.setOnClickListener(v -> {
            String entered = etCaptionInput.getText().toString().trim();
            if (!entered.isEmpty()) {
                long[] range = parseStartEndMs();
                currentEmojiContext = entered;
                setBothTextInputs(entered);
                captionSegments.clear();
                captionSegments.add(new CaptionSegment("seg_0", entered, entered, range[0], range[1]));
                refreshTimelineUI();
                applyActiveBoxStyleToText(baseCaptionText);
                renderSpannedCaption();
                syncReactionPhotoForText(entered, 0);
                applyPlacementForSegment(captionSegments.get(0));
                tvCaption.setVisibility(View.VISIBLE);
                bringControlsToFront();
                playSelectedAnimation();
            }
        });

        if (btnAddTimelineLine != null) {
            btnAddTimelineLine.setOnClickListener(v -> {
                String entered = etCaptionInput.getText().toString().trim();
                if (entered.isEmpty()) {
                    Toast.makeText(this, "Pehle caption line likhein", Toast.LENGTH_SHORT).show();
                    return;
                }
                long[] range = parseStartEndMs();
                currentEmojiContext = entered;
                String segId = "seg_" + captionSegments.size();
                captionSegments.add(new CaptionSegment(segId, entered, entered, range[0], range[1]));

                double nextStartSec = range[1] / 1000.0;
                double nextEndSec = nextStartSec + 3.0;
                if (etStartSec != null) etStartSec.setText(String.format(Locale.US, "%.1f", nextStartSec));
                if (etEndSec != null) etEndSec.setText(String.format(Locale.US, "%.1f", nextEndSec));

                refreshTimelineUI();
                Toast.makeText(this, "Timeline line add ho gayi!", Toast.LENGTH_SHORT).show();
            });
        }

        btnBold.setOnClickListener(v -> toggleBoldOnSelection());
        btnHighlight.setOnClickListener(v -> toggleHighlightOnSelection());
        btnClearStyle.setOnClickListener(v -> resetStylesOnSelection());

        btnAddFont.setOnClickListener(v ->
                pickFontLauncher.launch(new String[]{"font/*", "application/x-font-ttf", "application/x-font-otf", "application/octet-stream", "*/*"}));

        setupColorButtons();
        setupFontButtons();

        btnPlayPause.setOnClickListener(v -> {
            if (videoView.isPlaying()) {
                videoView.pause();
                btnPlayPause.setImageResource(android.R.drawable.ic_media_play);
            } else {
                videoView.start();
                btnPlayPause.setImageResource(android.R.drawable.ic_media_pause);
                playSelectedAnimation();
            }
        });

        setupDraggableCaption();
        setupDraggableReactionPhoto();
        handler.post(timeUpdater);
    }

    private void bindViews() {
        rootCanvas = findViewById(R.id.rootCanvas);
        videoView = findViewById(R.id.videoView);
        ivReactionPhoto = findViewById(R.id.ivReactionPhoto);
        tvCaption = findViewById(R.id.tvCaption);
        tvTime = findViewById(R.id.tvTime);
        tvSelectionStatus = findViewById(R.id.tvSelectionStatus);
        tvVoiceHint = findViewById(R.id.tvVoiceHint);
        tvTimelineSummary = findViewById(R.id.tvTimelineSummary);
        tvActiveTemplateBadge = findViewById(R.id.tvActiveTemplateBadge);
        tvIconLangLabel = findViewById(R.id.tvIconLangLabel);
        tvIconEmojiLabel = findViewById(R.id.tvIconEmojiLabel);
        tvSheetSpokenLang = findViewById(R.id.tvSheetSpokenLang);
        tvSheetTranslateMode = findViewById(R.id.tvSheetTranslateMode);
        tvCardEmojiStatus = findViewById(R.id.tvCardEmojiStatus);
        tvCardGranularity = findViewById(R.id.tvCardGranularity);
        timelineListContainer = findViewById(R.id.timelineListContainer);
        timelineBlocksRow = findViewById(R.id.timelineBlocksRow);
        templateGridContainer = findViewById(R.id.templateGridContainer);

        editorPanel = findViewById(R.id.editorPanel);
        bottomBar = findViewById(R.id.bottomBar);
        panelAiCaptionsSheet = findViewById(R.id.panelAiCaptionsSheet);
        panelCaptionInput = findViewById(R.id.panelCaptionInput);
        panelHighlight = findViewById(R.id.panelHighlight);
        panelColour = findViewById(R.id.panelColour);
        panelFont = findViewById(R.id.panelFont);
        panelAnimation = findViewById(R.id.panelAnimation);
        panelTemplate = findViewById(R.id.panelTemplate);

        iconPickVideo = findViewById(R.id.iconPickVideo);
        iconPhotos = findViewById(R.id.iconPhotos);
        iconCaptionText = findViewById(R.id.iconCaptionText);
        iconAutoCaption = findViewById(R.id.iconAutoCaption);
        iconVoiceMic = findViewById(R.id.iconVoiceMic);
        iconLang = findViewById(R.id.iconLang);
        iconHighlight = findViewById(R.id.iconHighlight);
        iconColour = findViewById(R.id.iconColour);
        iconFont = findViewById(R.id.iconFont);
        iconAnim = findViewById(R.id.iconAnim);
        iconEmoji = findViewById(R.id.iconEmoji);
        iconTemplate = findViewById(R.id.iconTemplate);

        etCaptionInput = findViewById(R.id.etCaptionInput);
        etStyleText = findViewById(R.id.etStyleText);
        etStartSec = findViewById(R.id.etStartSec);
        etEndSec = findViewById(R.id.etEndSec);
        btnApplyCaption = findViewById(R.id.btnApplyCaption);
        btnAddTimelineLine = findViewById(R.id.btnAddTimelineLine);
        btnSelectWord = findViewById(R.id.btnSelectWord);
        btnSelectAll = findViewById(R.id.btnSelectAll);
        btnClearSel = findViewById(R.id.btnClearSel);
        btnBold = findViewById(R.id.btnBold);
        btnHighlight = findViewById(R.id.btnHighlight);
        btnClearStyle = findViewById(R.id.btnClearStyle);
        btnAddFont = findViewById(R.id.btnAddFont);
        btnExportCaption = findViewById(R.id.btnExportCaption);
        btnCloseAiSheet = findViewById(R.id.btnCloseAiSheet);
        btnRunAiRecognize = findViewById(R.id.btnRunAiRecognize);
        btnPlayPause = findViewById(R.id.btnPlayPause);
    }

    private void renderTemplateGrid() {
        if (templateGridContainer == null) return;
        templateGridContainer.removeAllViews();

        List<TypographyStyleCatalog.TemplateBox> filtered = new ArrayList<>();
        for (TypographyStyleCatalog.TemplateBox box : TypographyStyleCatalog.getAllTemplates()) {
            if ("ALL".equals(activeCategoryTab)) {
                filtered.add(box);
            } else if ("HAPPY_LAUGH".equals(activeCategoryTab)
                    && ("HAPPY".equals(box.moodTag) || "LAUGH".equals(box.moodTag))) {
                filtered.add(box);
            } else if ("MOOD".equals(activeCategoryTab)
                    && ("LOVE".equals(box.moodTag) || "SAD".equals(box.moodTag) || "NIGHT".equals(box.moodTag))) {
                filtered.add(box);
            } else if ("SCATTER".equals(activeCategoryTab)
                    && ("SCATTER".equals(box.moodTag) || "PUNCH".equals(box.moodTag)
                    || "COMIC".equals(box.moodTag) || "QUOTE".equals(box.moodTag)
                    || "MINIMAL".equals(box.moodTag))) {
                filtered.add(box);
            }
        }
        if (filtered.isEmpty()) {
            filtered.addAll(TypographyStyleCatalog.getAllTemplates());
        }

        LinearLayout currentRow = null;
        for (int i = 0; i < filtered.size(); i++) {
            if (i % 2 == 0) {
                currentRow = new LinearLayout(this);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                rowLp.setMargins(0, 0, 0, 8);
                currentRow.setLayoutParams(rowLp);
                templateGridContainer.addView(currentRow);
            }

            TypographyStyleCatalog.TemplateBox box = filtered.get(i);
            TextView card = new TextView(this);
            card.setText(box.title + "\n[" + box.moodTag + "]");
            card.setGravity(Gravity.CENTER);
            card.setMinHeight(dpToPx(58));
            card.setPadding(dpToPx(8), dpToPx(8), dpToPx(8), dpToPx(8));
            card.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);

            int cardBg = (box.boxBgColor != null) ? box.boxBgColor : Color.parseColor("#201D2E");
            card.setBackgroundColor(cardBg);
            card.setTextColor(box.accentTextColor);
            if (box.glowColor != null && box.glowRadius > 0f) {
                card.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
                card.setShadowLayer(box.glowRadius * 0.6f, 0f, 0f, box.glowColor);
            }
            int styleFlags = (box.bold ? Typeface.BOLD : Typeface.NORMAL)
                    | (box.italic ? Typeface.ITALIC : Typeface.NORMAL);
            card.setTypeface(currentFont, styleFlags);

            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
            );
            if (i % 2 != 0) {
                cardLp.setMargins(dpToPx(6), 0, 0, 0);
            }
            card.setLayoutParams(cardLp);

            card.setOnClickListener(v -> applyTemplateBox(box));
            currentRow.addView(card);
        }
    }

    private void applyTemplateBox(TypographyStyleCatalog.TemplateBox box) {
        activeBox = box;
        activeBaseColor = box.baseTextColor;
        activeFocusColor = box.accentTextColor;
        activeBoxBg = box.boxBgColor;
        activeGlowColor = box.glowColor;
        activeGlowRadius = box.glowRadius;
        activeBoldAll = box.bold;
        activeItalic = box.italic;
        currentAnim = box.defaultEntryAnim;

        int styleFlags = (box.bold ? Typeface.BOLD : Typeface.NORMAL)
                | (box.italic ? Typeface.ITALIC : Typeface.NORMAL);
        currentFont = Typeface.create(currentFont, styleFlags);
        tvCaption.setTypeface(currentFont);

        placementController.clearGlobalCaptionPosition();
        applyPlacementForSegment(activeSegment);

        if (!baseCaptionText.trim().isEmpty()) {
            applyActiveBoxStyleToText(baseCaptionText);
            renderSpannedCaption();
            tvCaption.setVisibility(View.VISIBLE);
            bringControlsToFront();
            playSelectedAnimation();
        }

        updateBadgeLabels();
        Toast.makeText(this, "Box: " + box.title, Toast.LENGTH_SHORT).show();
    }

    private void applyActiveBoxStyleToText(String text) {
        syncCharStylesLength(text.length());
        for (CharStyle cs : charStyles) {
            cs.bold = activeBoldAll;
            cs.bg = false;
            cs.color = activeBaseColor;
        }
        if (text.isEmpty() || activeFocusColor == null) return;

        int bestStart = -1;
        int bestEnd = -1;
        int bestLen = 0;

        int i = 0;
        int n = text.length();
        while (i < n) {
            while (i < n && Character.isWhitespace(text.charAt(i))) i++;
            int start = i;
            while (i < n && !Character.isWhitespace(text.charAt(i))) i++;
            int end = i;
            int len = end - start;
            if (len >= 2 && len > bestLen) {
                bestLen = len;
                bestStart = start;
                bestEnd = end;
            }
        }

        if (bestStart >= 0 && bestEnd > bestStart) {
            for (int k = bestStart; k < bestEnd; k++) {
                charStyles.get(k).bold = true;
                charStyles.get(k).color = activeFocusColor;
            }
        }
    }

    private void applyPlacementForSegment(CaptionSegment seg) {
        if (rootCanvas == null || tvCaption == null) return;
        int marginPx = dpToPx(12);

        TypographyPlacementController.CustomPosition custom =
                (seg != null) ? placementController.getSegmentPosition(seg.id) : null;
        if (custom == null) {
            custom = placementController.getGlobalCaptionPosition();
        }

        if (custom != null) {
            placementController.applyPosition(rootCanvas, tvCaption, new PointF(custom.x, custom.y), marginPx);
        } else {
            PointF preset = placementController.computePresetPosition(
                    rootCanvas, tvCaption, activeBox.placementHint, marginPx
            );
            placementController.applyPosition(rootCanvas, tvCaption, preset, marginPx);
        }

        TypographyPlacementController.CustomPosition imgCustom = placementController.getReactionImagePosition();
        if (imgCustom != null && ivReactionPhoto != null && ivReactionPhoto.getVisibility() == View.VISIBLE) {
            placementController.applyPosition(rootCanvas, ivReactionPhoto, new PointF(imgCustom.x, imgCustom.y), marginPx);
        }
    }

    private void syncReactionPhotoForText(String spokenText, int index) {
        if (reactionPhotos.isEmpty() || ivReactionPhoto == null) return;
        ReactionImageMatcher.ReactionPhoto best =
                ReactionImageMatcher.pickBestPhoto(reactionPhotos, spokenText, index);
        if (best != null) {
            showReactionPhoto(best);
        }
    }

    private void showReactionPhoto(ReactionImageMatcher.ReactionPhoto photo) {
        if (photo == null || photo.uri == null || ivReactionPhoto == null) return;
        ivReactionPhoto.setVisibility(View.VISIBLE);
        ivReactionPhoto.setImageURI(photo.uri);
        bringControlsToFront();
    }

    private String queryDisplayName(Uri uri) {
        String result = "";
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    result = cursor.getString(idx);
                }
            }
        } catch (Exception ignored) {}
        if (result == null || result.isEmpty()) {
            result = uri.getLastPathSegment() != null ? uri.getLastPathSegment() : "";
        }
        return result;
    }

    private void setupCategoryAndAnimationButtons() {
        bindCategoryBtn(R.id.btnCatAll, "ALL");
        bindCategoryBtn(R.id.btnCatHappyLaugh, "HAPPY_LAUGH");
        bindCategoryBtn(R.id.btnCatMood, "MOOD");
        bindCategoryBtn(R.id.btnCatScatter, "SCATTER");

        bindAnim(R.id.btnAnimPopIn, "POP_IN");
        bindAnim(R.id.btnAnimSlideUp, "SLIDE_UP");
        bindAnim(R.id.btnAnimSlideDown, "SLIDE_DOWN");
        bindAnim(R.id.btnAnimSlideLeft, "SLIDE_LEFT");
        bindAnim(R.id.btnAnimSlideRight, "SLIDE_RIGHT");
        bindAnim(R.id.btnAnimWipeReveal, "WIPE_REVEAL");
        bindAnim(R.id.btnAnimZoomIn, "ZOOM_IN");
        bindAnim(R.id.btnAnimZoomOut, "ZOOM_OUT");
        bindAnim(R.id.btnAnimFadeIn, "FADE_IN");
        bindAnim(R.id.btnAnimDropBounce, "DROP_BOUNCE");
        bindAnim(R.id.btnAnimTiltSwing, "TILT_SWING");
        bindAnim(R.id.btnAnimPulseBeat, "PULSE_BEAT");
        bindAnim(R.id.btnAnimShakeHit, "SHAKE_HIT");
        bindAnim(R.id.btnAnimFloatSway, "FLOAT_SWAY");
        bindAnim(R.id.btnAnimHighlightFlash, "HIGHLIGHT_FLASH");
        bindAnim(R.id.btnAnimFadeOut, "FADE_OUT");
        bindAnim(R.id.btnAnimSlideOut, "SLIDE_OUT");
        bindAnim(R.id.btnAnimShrinkOut, "SHRINK_OUT");

        bindAnim(R.id.btnAnimSubPop, "POP_IN");
        bindAnim(R.id.btnAnimSubSlideUp, "SLIDE_UP");
        bindAnim(R.id.btnAnimSubBounce, "DROP_BOUNCE");
        bindAnim(R.id.btnAnimSubShake, "SHAKE_HIT");
        bindAnim(R.id.btnAnimSubFloat, "FLOAT_SWAY");
    }

    private void bindCategoryBtn(int btnId, String catCode) {
        Button btn = findViewById(btnId);
        if (btn != null) {
            btn.setOnClickListener(v -> {
                activeCategoryTab = catCode;
                renderTemplateGrid();
            });
        }
    }

    private void setupAiSheetControls() {
        if (btnCloseAiSheet != null) {
            btnCloseAiSheet.setOnClickListener(v -> {
                if (panelAiCaptionsSheet != null) panelAiCaptionsSheet.setVisibility(View.GONE);
                if (editorPanel != null) editorPanel.setVisibility(View.GONE);
            });
        }

        View rowLang = findViewById(R.id.rowSpokenLang);
        if (rowLang != null) {
            rowLang.setOnClickListener(v -> {
                langModeIndex = (langModeIndex + 1) % 3;
                updateLanguageLabels();
                updateSheetLabels();
            });
        }

        View rowTrans = findViewById(R.id.rowTranslateMode);
        if (rowTrans != null) {
            rowTrans.setOnClickListener(v -> {
                translateModeIndex = (translateModeIndex + 1) % 4;
                updateSheetLabels();
            });
        }

        View cardEmojis = findViewById(R.id.cardAiEmojis);
        if (cardEmojis != null) {
            cardEmojis.setOnClickListener(v -> {
                isEmojiOn = !isEmojiOn;
                if (tvIconEmojiLabel != null) {
                    tvIconEmojiLabel.setText(isEmojiOn ? "Emoji On" : "Emoji Off");
                }
                updateSheetLabels();
                renderSpannedCaption();
            });
        }

        View cardGran = findViewById(R.id.cardAiGranularity);
        if (cardGran != null) {
            cardGran.setOnClickListener(v -> {
                splitMode = "LINE_BY_LINE".equals(splitMode) ? "WORD_BY_WORD" : "LINE_BY_LINE";
                if (!lastRawSegments.isEmpty()) {
                    rebuildSegmentsFromRaw();
                }
                updateSheetLabels();
                updateBadgeLabels();
            });
        }

        if (btnRunAiRecognize != null) {
            btnRunAiRecognize.setOnClickListener(v -> startGroqAutoCaption());
        }
    }

    private void setupExportButton() {
        if (btnExportCaption != null) {
            btnExportCaption.setOnClickListener(v -> {
                if (captionSegments.isEmpty()) {
                    Toast.makeText(this, "Export karne ke liye pehle captions banayein", Toast.LENGTH_SHORT).show();
                    return;
                }
                StringBuilder srt = new StringBuilder();
                for (int i = 0; i < captionSegments.size(); i++) {
                    CaptionSegment seg = captionSegments.get(i);
                    srt.append(i + 1).append("\n")
                            .append(formatSrtTime(seg.startMs)).append(" --> ").append(formatSrtTime(seg.endMs)).append("\n")
                            .append(seg.text).append("\n\n");
                }
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Typography Captions SRT", srt.toString()));
                }
                Toast.makeText(
                        this,
                        captionSegments.size() + " captions SRT clipboard mein copy ho gaye!",
                        Toast.LENGTH_LONG
                ).show();
            });
        }
    }

    private String formatSrtTime(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long millis = Math.max(0L, ms % 1000L);
        long hrs = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hrs, mins, secs, millis);
    }

    private String formatClock(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long mins = totalSec / 60L;
        long secs = totalSec % 60L;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }

    private int dpToPx(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void updateSheetLabels() {
        String langText = "HINDI".equals(getCurrentLangMode()) ? "Hindi >"
                : ("EN".equals(getCurrentLangMode()) ? "English >" : "Hinglish >");
        if (tvSheetSpokenLang != null) tvSheetSpokenLang.setText(langText);

        String transText = "No Translation >";
        if (translateModeIndex == 1) transText = "Hinglish >";
        else if (translateModeIndex == 2) transText = "Hindi >";
        else if (translateModeIndex == 3) transText = "English >";
        if (tvSheetTranslateMode != null) tvSheetTranslateMode.setText(transText);

        if (tvCardEmojiStatus != null) {
            tvCardEmojiStatus.setText(isEmojiOn ? "Emojis: ON" : "Emojis: OFF");
        }
        if (tvCardGranularity != null) {
            tvCardGranularity.setText("WORD_BY_WORD".equals(splitMode) ? "Mode: Word by Word" : "Mode: Line by Line");
        }
    }

    private void updateBadgeLabels() {
        if (tvActiveTemplateBadge != null) {
            tvActiveTemplateBadge.setText("Box: " + activeBox.title);
        }
        if (tvTimelineSummary != null) {
            tvTimelineSummary.setText(captionSegments.size() + " blocks • " + reactionPhotos.size() + " photos");
        }
    }

    private void setupVideoListeners() {
        if (videoView == null) return;
        videoView.setOnPreparedListener(mp -> {
            mp.setLooping(false);
            videoDurationMs = Math.max(0L, mp.getDuration());
            bringControlsToFront();
        });
        videoView.setOnCompletionListener(mp -> {
            if (btnPlayPause != null) {
                btnPlayPause.setImageResource(android.R.drawable.ic_media_play);
            }
            activeSegment = null;
        });
    }

    private String getCurrentLangMode() {
        if (langModeIndex == 1) return "HINDI";
        if (langModeIndex == 2) return "EN";
        return "HINGLISH";
    }

    private void updateLanguageLabels() {
        String mode = getCurrentLangMode();
        String label = "HINDI".equals(mode) ? "Hindi" : ("EN".equals(mode) ? "EN" : "Hinglish");
        if (tvIconLangLabel != null) tvIconLangLabel.setText(label);
        if (tvVoiceHint != null) tvVoiceHint.setText(label);
    }

    private String pickContextualEmoji(String currentText, String sentenceContext) {
        ReactionImageMatcher.Mood mood = ReactionImageMatcher.detectMoodFromText(
                (currentText == null ? "" : currentText) + " " + (sentenceContext == null ? "" : sentenceContext)
        );
        switch (mood) {
            case LAUGH:
                return "😂";
            case HAPPY:
                return "😊";
            case SAD:
                return "💔";
            case LOVE:
                return "❤️";
            case NIGHT:
                return "🌙";
            case ENERGETIC:
                return "🔥";
            case GENERAL:
            default:
                return "✨";
        }
    }

    private void rebuildSegmentsFromRaw() {
        if (lastRawSegments.isEmpty()) return;
        captionSegments.clear();

        if ("WORD_BY_WORD".equals(splitMode)) {
            int segCounter = 0;
            for (GroqTranscriber.SegmentResult seg : lastRawSegments) {
                String[] words = seg.text.trim().split("\\s+");
                List<String> validWords = new ArrayList<>();
                for (String w : words) {
                    if (!w.trim().isEmpty()) validWords.add(w.trim());
                }
                if (validWords.isEmpty()) continue;

                long totalDur = Math.max(500L, seg.endMs - seg.startMs);
                long step = totalDur / validWords.size();
                for (int wIdx = 0; wIdx < validWords.size(); wIdx++) {
                    long wStart = seg.startMs + (wIdx * step);
                    long wEnd = (wIdx == validWords.size() - 1) ? seg.endMs : (wStart + Math.max(220L, step));
                    captionSegments.add(new CaptionSegment(
                            "seg_" + (segCounter++),
                            validWords.get(wIdx),
                            seg.text,
                            wStart,
                            wEnd
                    ));
                }
            }
        } else {
            for (int i = 0; i < lastRawSegments.size(); i++) {
                GroqTranscriber.SegmentResult seg = lastRawSegments.get(i);
                captionSegments.add(new CaptionSegment("seg_" + i, seg.text, seg.text, seg.startMs, seg.endMs));
            }
        }

        refreshTimelineUI();
        updateBadgeLabels();
        if (!captionSegments.isEmpty()) {
            CaptionSegment first = captionSegments.get(0);
            activeSegment = first;
            baseCaptionText = first.text;
            currentEmojiContext = first.sentenceContext;
            applyActiveBoxStyleToText(baseCaptionText);
            renderSpannedCaption();
            syncReactionPhotoForText(first.sentenceContext, 0);
            applyPlacementForSegment(first);
            tvCaption.setVisibility(View.VISIBLE);
            bringControlsToFront();
            playSelectedAnimation();
        }
    }

    private long[] parseStartEndMs() {
        double startSec = 0.0;
        double endSec = 3.0;
        try {
            if (etStartSec != null && !etStartSec.getText().toString().trim().isEmpty()) {
                startSec = Math.max(0.0, Double.parseDouble(etStartSec.getText().toString().trim()));
            }
        } catch (NumberFormatException ignored) {}

        try {
            if (etEndSec != null && !etEndSec.getText().toString().trim().isEmpty()) {
                endSec = Double.parseDouble(etEndSec.getText().toString().trim());
            }
        } catch (NumberFormatException ignored) {}

        if (endSec <= startSec) {
            endSec = startSec + 2.5;
        }
        return new long[]{Math.round(startSec * 1000.0), Math.round(endSec * 1000.0)};
    }

    private void refreshTimelineUI() {
        if (timelineListContainer != null) {
            timelineListContainer.removeAllViews();
        }
        if (timelineBlocksRow != null) {
            timelineBlocksRow.removeAllViews();
        }

        for (int i = 0; i < captionSegments.size(); i++) {
            CaptionSegment seg = captionSegments.get(i);
            final int segIndex = i;

            if (timelineBlocksRow != null) {
                TextView pill = new TextView(this);
                pill.setText(seg.text);
                pill.setSingleLine(true);
                pill.setTextColor(Color.WHITE);
                pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                pill.setTypeface(Typeface.DEFAULT_BOLD);
                pill.setBackgroundColor(Color.parseColor("#7C3AED"));
                pill.setPadding(dpToPx(8), dpToPx(4), dpToPx(8), dpToPx(4));

                LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                pillLp.setMargins(0, 0, dpToPx(6), 0);
                pill.setLayoutParams(pillLp);

                pill.setOnClickListener(v -> jumpToSegment(seg, segIndex));
                timelineBlocksRow.addView(pill);
            }

            if (timelineListContainer != null) {
                TextView row = new TextView(this);
                String label = String.format(Locale.US, "#%d [%.1fs - %.1fs]: %s",
                        i + 1, seg.startMs / 1000f, seg.endMs / 1000f, seg.text);
                row.setText(label);
                row.setTextColor(Color.WHITE);
                row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                row.setBackgroundColor(Color.parseColor("#201D2E"));
                row.setPadding(8, 6, 8, 6);

                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                );
                lp.setMargins(0, 0, 0, 4);
                row.setLayoutParams(lp);

                row.setOnClickListener(v -> jumpToSegment(seg, segIndex));
                timelineListContainer.addView(row);
            }
        }
        updateBadgeLabels();
    }

    private void jumpToSegment(CaptionSegment seg, int index) {
        activeSegment = seg;
        currentEmojiContext = seg.sentenceContext;
        setBothTextInputs(seg.text);
        if (etStartSec != null) etStartSec.setText(String.format(Locale.US, "%.1f", seg.startMs / 1000f));
        if (etEndSec != null) etEndSec.setText(String.format(Locale.US, "%.1f", seg.endMs / 1000f));
        if (videoView != null) {
            videoView.seekTo((int) seg.startMs);
        }
        applyActiveBoxStyleToText(baseCaptionText);
        renderSpannedCaption();
        syncReactionPhotoForText(seg.sentenceContext, index);
        applyPlacementForSegment(seg);
        tvCaption.setVisibility(View.VISIBLE);
        bringControlsToFront();
        playSelectedAnimation();
    }

    private void syncTypographyWithTime(long currentPos) {
        if (captionSegments.isEmpty()) {
            tvCaption.setVisibility(View.INVISIBLE);
            return;
        }

        CaptionSegment matched = null;
        int matchedIndex = 0;
        for (int i = 0; i < captionSegments.size(); i++) {
            CaptionSegment seg = captionSegments.get(i);
            long nextStart = (i + 1 < captionSegments.size())
                    ? captionSegments.get(i + 1).startMs
                    : (seg.endMs + 1500L);
            if (currentPos >= seg.startMs && currentPos <= Math.max(seg.endMs, nextStart - 1L)) {
                matched = seg;
                matchedIndex = i;
                break;
            }
        }

        if (matched != null) {
            tvCaption.setVisibility(View.VISIBLE);
            if (activeSegment != matched) {
                activeSegment = matched;
                baseCaptionText = matched.text;
                currentEmojiContext = matched.sentenceContext;
                applyActiveBoxStyleToText(baseCaptionText);
                renderSpannedCaption();
                syncReactionPhotoForText(matched.sentenceContext, matchedIndex);
                applyPlacementForSegment(matched);
                bringControlsToFront();
                playSelectedAnimation();
            }
        } else {
            activeSegment = null;
            tvCaption.setVisibility(View.INVISIBLE);
        }
    }

    private void setBothTextInputs(String text) {
        isSyncingText = true;
        baseCaptionText = text;
        if (etCaptionInput != null) {
            etCaptionInput.setText(text);
            etCaptionInput.setSelection(text.length());
        }
        if (etStyleText != null) {
            etStyleText.setText(text);
            etStyleText.setSelection(text.length());
        }
        isSyncingText = false;
    }

    private EditText getActiveStyleInput() {
        if (etStyleText != null && etStyleText.getVisibility() == View.VISIBLE) {
            return etStyleText;
        }
        return etCaptionInput;
    }

    private void startGroqAutoCaption() {
        if (isGeneratingAutoCc) {
            Toast.makeText(this, "Auto CC pehle se chal raha hai...", Toast.LENGTH_SHORT).show();
            return;
        }
        if (selectedVideoUri == null) {
            Toast.makeText(this, "Pehle Audio/Vid icon se voice/audio chunein", Toast.LENGTH_SHORT).show();
            return;
        }

        String apiKey = BuildConfig.GROQ_API_KEY;
        String langMode = getCurrentLangMode();

        isGeneratingAutoCc = true;
        Toast.makeText(this, "Voice se captions ban rahe hain...", Toast.LENGTH_SHORT).show();

        GroqTranscriber.transcribeUri(
                this,
                selectedVideoUri,
                apiKey,
                langMode,
                new GroqTranscriber.Callback() {
                    @Override
                    public void onSuccess(List<GroqTranscriber.SegmentResult> segments) {
                        runOnUiThread(() -> {
                            isGeneratingAutoCc = false;

                            lastRawSegments.clear();
                            lastRawSegments.addAll(segments);
                            rebuildSegmentsFromRaw();

                            if (panelAiCaptionsSheet != null) panelAiCaptionsSheet.setVisibility(View.GONE);
                            if (editorPanel != null) editorPanel.setVisibility(View.GONE);

                            if (videoView != null) {
                                videoView.seekTo(0);
                                if (!videoView.isPlaying()) {
                                    videoView.start();
                                    btnPlayPause.setImageResource(android.R.drawable.ic_media_pause);
                                }
                            }
                            Toast.makeText(
                                    MainActivity.this,
                                    captionSegments.size() + " captions ready!",
                                    Toast.LENGTH_SHORT
                            ).show();
                        });
                    }

                    @Override
                    public void onError(String message) {
                        runOnUiThread(() -> {
                            isGeneratingAutoCc = false;
                            Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                        });
                    }
                }
        );
    }

    private void setupDockIcons() {
        iconPickVideo.setOnClickListener(v -> {
            highlightDockIcon(v);
            pickVideoLauncher.launch("*/*");
        });

        if (iconPhotos != null) {
            iconPhotos.setOnClickListener(v -> {
                highlightDockIcon(v);
                pickPhotosLauncher.launch("image/*");
            });
        }

        iconCaptionText.setOnClickListener(v -> {
            highlightDockIcon(v);
            toggleSubPanel(panelCaptionInput);
        });

        if (iconTemplate != null) {
            iconTemplate.setOnClickListener(v -> {
                highlightDockIcon(v);
                renderTemplateGrid();
                toggleSubPanel(panelTemplate);
            });
        }

        iconAutoCaption.setOnClickListener(v -> {
            highlightDockIcon(v);
            updateSheetLabels();
            toggleSubPanel(panelAiCaptionsSheet);
        });

        iconVoiceMic.setOnClickListener(v -> {
            highlightDockIcon(v);
            startSpeechRecognition("Bolien...");
        });

        iconLang.setOnClickListener(v -> {
            highlightDockIcon(v);
            langModeIndex = (langModeIndex + 1) % 3;
            updateLanguageLabels();
            updateSheetLabels();
        });

        iconHighlight.setOnClickListener(v -> {
            highlightDockIcon(v);
            toggleSubPanel(panelHighlight);
        });

        iconColour.setOnClickListener(v -> {
            highlightDockIcon(v);
            toggleSubPanel(panelColour);
        });

        iconFont.setOnClickListener(v -> {
            highlightDockIcon(v);
            toggleSubPanel(panelFont);
        });

        iconAnim.setOnClickListener(v -> {
            highlightDockIcon(v);
            toggleSubPanel(panelAnimation);
        });

        iconEmoji.setOnClickListener(v -> {
            highlightDockIcon(v);
            isEmojiOn = !isEmojiOn;
            if (tvIconEmojiLabel != null) {
                tvIconEmojiLabel.setText(isEmojiOn ? "Emoji On" : "Emoji Off");
            }
            updateSheetLabels();
            if (!baseCaptionText.trim().isEmpty()) {
                renderSpannedCaption();
                playSelectedAnimation();
            }
        });
    }

    private void highlightDockIcon(View clicked) {
        if (activeDockIcon != null) {
            activeDockIcon.setBackgroundColor(Color.TRANSPARENT);
            activeDockIcon.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
        }
        activeDockIcon = clicked;
        if (activeDockIcon != null) {
            activeDockIcon.setBackgroundColor(Color.parseColor("#2A2440"));
            activeDockIcon.animate().scaleX(1.14f).scaleY(1.14f).setDuration(160).start();
        }
    }

    private void startSpeechRecognition(String promptText) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        if ("EN".equals(getCurrentLangMode())) {
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "en-IN");
        } else {
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN");
            intent.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
        }
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, promptText);

        try {
            voiceInputLauncher.launch(intent);
        } catch (Exception e) {
            Toast.makeText(this, "Speech Recognition service available nahi hai", Toast.LENGTH_LONG).show();
        }
    }

    private void syncCharStylesLength(int targetLen) {
        while (charStyles.size() < targetLen) {
            charStyles.add(new CharStyle());
        }
        while (charStyles.size() > targetLen) {
            charStyles.remove(charStyles.size() - 1);
        }
    }

    private void toggleSubPanel(View targetPanel) {
        if (targetPanel == null || editorPanel == null) return;
        boolean willShow = targetPanel.getVisibility() != View.VISIBLE;

        if (panelAiCaptionsSheet != null) panelAiCaptionsSheet.setVisibility(View.GONE);
        if (panelCaptionInput != null) panelCaptionInput.setVisibility(View.GONE);
        if (panelHighlight != null) panelHighlight.setVisibility(View.GONE);
        if (panelColour != null) panelColour.setVisibility(View.GONE);
        if (panelFont != null) panelFont.setVisibility(View.GONE);
        if (panelAnimation != null) panelAnimation.setVisibility(View.GONE);
        if (panelTemplate != null) panelTemplate.setVisibility(View.GONE);

        if (willShow) {
            targetPanel.setVisibility(View.VISIBLE);
            editorPanel.setVisibility(View.VISIBLE);
            updateSelectionStatus();
        } else {
            editorPanel.setVisibility(View.GONE);
        }
        bringControlsToFront();
    }

    private void setupSelectionButtons() {
        btnSelectWord.setOnClickListener(v -> {
            EditText targetInput = getActiveStyleInput();
            String text = targetInput.getText().toString();
            if (text.isEmpty()) return;

            int cursor = Math.max(0, Math.min(targetInput.getSelectionStart(), text.length()));
            int start = cursor;
            int end = cursor;

            while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
                start--;
            }
            while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
                end++;
            }

            if (start == end) {
                start = 0;
                end = Math.min(text.length(), text.indexOf(' ') > 0 ? text.indexOf(' ') : text.length());
            }

            targetInput.requestFocus();
            targetInput.setSelection(start, end);
            updateSelectionStatus();
        });

        btnSelectAll.setOnClickListener(v -> {
            EditText targetInput = getActiveStyleInput();
            String text = targetInput.getText().toString();
            if (!text.isEmpty()) {
                targetInput.requestFocus();
                targetInput.setSelection(0, text.length());
                updateSelectionStatus();
            }
        });

        btnClearSel.setOnClickListener(v -> {
            EditText targetInput = getActiveStyleInput();
            int pos = Math.max(0, targetInput.getSelectionEnd());
            targetInput.setSelection(Math.min(pos, targetInput.getText().length()));
            updateSelectionStatus();
        });
    }

    private void updateSelectionStatus() {
        if (tvSelectionStatus == null) return;
        EditText targetInput = getActiveStyleInput();
        int start = targetInput.getSelectionStart();
        int end = targetInput.getSelectionEnd();
        if (start > end) {
            int t = start;
            start = end;
            end = t;
        }
        if (start >= 0 && end > start && end <= baseCaptionText.length()) {
            String selected = baseCaptionText.substring(start, end);
            tvSelectionStatus.setText("Selected: \"" + selected + "\" (" + start + "-" + end + ")");
        } else {
            tvSelectionStatus.setText("Selected: Kuch select nahi (Poora text)");
        }
    }

    private int[] getTargetRange() {
        EditText targetInput = getActiveStyleInput();
        int start = targetInput.getSelectionStart();
        int end = targetInput.getSelectionEnd();
        int len = baseCaptionText.length();

        if (start < 0 || end < 0 || start == end) {
            return new int[]{0, len};
        }
        if (start > end) {
            int t = start;
            start = end;
            end = t;
        }
        start = Math.max(0, Math.min(start, len));
        end = Math.max(start, Math.min(end, len));
        return new int[]{start, end};
    }

    private void toggleBoldOnSelection() {
        syncCharStylesLength(baseCaptionText.length());
        int[] range = getTargetRange();
        boolean anyNotBold = false;
        for (int i = range[0]; i < range[1]; i++) {
            if (!charStyles.get(i).bold) {
                anyNotBold = true;
                break;
            }
        }
        for (int i = range[0]; i < range[1]; i++) {
            charStyles.get(i).bold = anyNotBold;
        }
        renderSpannedCaption();
        bringControlsToFront();
    }

    private void toggleHighlightOnSelection() {
        syncCharStylesLength(baseCaptionText.length());
        int[] range = getTargetRange();
        boolean anyNotBg = false;
        for (int i = range[0]; i < range[1]; i++) {
            if (!charStyles.get(i).bg) {
                anyNotBg = true;
                break;
            }
        }
        for (int i = range[0]; i < range[1]; i++) {
            charStyles.get(i).bg = anyNotBg;
        }
        renderSpannedCaption();
        bringControlsToFront();
    }

    private void applyColorOnSelection(int color) {
        activeFocusColor = color;
        activeGlowColor = color;
        activeGlowRadius = 16f;
        syncCharStylesLength(baseCaptionText.length());
        int[] range = getTargetRange();
        for (int i = range[0]; i < range[1]; i++) {
            charStyles.get(i).color = color;
        }
        renderSpannedCaption();
        bringControlsToFront();
    }

    private void resetStylesOnSelection() {
        activeBoxBg = Color.parseColor("#AA000000");
        activeGlowColor = null;
        activeGlowRadius = 0f;
        tvCaption.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
        syncCharStylesLength(baseCaptionText.length());
        int[] range = getTargetRange();
        for (int i = range[0]; i < range[1]; i++) {
            CharStyle cs = charStyles.get(i);
            cs.bold = false;
            cs.bg = false;
            cs.color = null;
        }
        renderSpannedCaption();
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
            btn.setOnClickListener(v -> applyColorOnSelection(color));
        }
    }

    private void setupFontButtons() {
        bindFont(R.id.btnFontDefault, Typeface.DEFAULT);
        bindFont(R.id.btnFontBoldStyle, Typeface.defaultFromStyle(Typeface.BOLD));
        bindFont(R.id.btnFontItalic, Typeface.defaultFromStyle(Typeface.ITALIC));
        bindFont(R.id.btnFontBoldItalic, Typeface.defaultFromStyle(Typeface.BOLD_ITALIC));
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

    private void loadCustomFontFromUri(Uri uri) {
        try {
            File outFile = new File(getCacheDir(), "custom_font_" + System.currentTimeMillis() + ".ttf");
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(outFile)) {
                if (in == null) {
                    Toast.makeText(this, "Font file padh nahi payi", Toast.LENGTH_SHORT).show();
                    return;
                }
                byte[] buf = new byte[4096];
                int len;
                while ((len = in.read(buf)) > 0) {
                    out.write(buf, 0, len);
                }
            }
            Typeface loaded = Typeface.createFromFile(outFile);
            if (loaded != null) {
                currentFont = loaded;
                tvCaption.setTypeface(currentFont);
                renderSpannedCaption();
                bringControlsToFront();
                Toast.makeText(this, "Custom font apply ho gaya!", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Valid .ttf / .otf font chunein", Toast.LENGTH_SHORT).show();
        }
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

    private void renderSpannedCaption() {
        if (baseCaptionText == null || baseCaptionText.trim().isEmpty()) {
            tvCaption.setText("");
            tvCaption.setVisibility(View.INVISIBLE);
            return;
        }

        syncCharStylesLength(baseCaptionText.length());
        String suffix = isEmojiOn ? (" " + pickContextualEmoji(baseCaptionText, currentEmojiContext)) : "";
        SpannableStringBuilder ssb = new SpannableStringBuilder(baseCaptionText + suffix);

        if (activeBoxBg != null) {
            tvCaption.setBackgroundColor(activeBoxBg);
        } else {
            tvCaption.setBackgroundColor(Color.TRANSPARENT);
        }

        if (activeGlowColor != null && activeGlowRadius > 0f) {
            tvCaption.setShadowLayer(activeGlowRadius, 0f, 0f, activeGlowColor);
        } else {
            tvCaption.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
        }

        for (int i = 0; i < baseCaptionText.length(); i++) {
            CharStyle cs = charStyles.get(i);
            if (cs.bold) {
                ssb.setSpan(new StyleSpan(Typeface.BOLD), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (cs.bg) {
                ssb.setSpan(new BackgroundColorSpan(Color.parseColor("#DD000000")), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (cs.color != null) {
                ssb.setSpan(new ForegroundColorSpan(cs.color), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
        tvCaption.setTranslationY(0f);
        tvCaption.setRotation(0f);

        String anim = (currentAnim == null) ? "POP_IN" : currentAnim;
        switch (anim) {
            case "POP_IN":
                tvCaption.setScaleX(0.35f);
                tvCaption.setScaleY(0.35f);
                tvCaption.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(new OvershootInterpolator()).setDuration(380).start();
                break;
            case "SLIDE_UP":
                tvCaption.setTranslationY(80f);
                tvCaption.setAlpha(0f);
                tvCaption.animate().translationY(0f).alpha(1f).setDuration(400).start();
                break;
            case "SLIDE_DOWN":
                tvCaption.setTranslationY(-80f);
                tvCaption.setAlpha(0f);
                tvCaption.animate().translationY(0f).alpha(1f).setDuration(400).start();
                break;
            case "SLIDE_LEFT":
                tvCaption.setAlpha(0f);
                tvCaption.animate().alpha(1f).setDuration(360).start();
                break;
            case "SLIDE_RIGHT":
                tvCaption.setAlpha(0f);
                tvCaption.animate().alpha(1f).setDuration(360).start();
                break;
            case "WIPE_REVEAL":
                tvCaption.post(() -> {
                    int w = tvCaption.getWidth();
                    int h = tvCaption.getHeight();
                    if (w > 0 && h > 0) {
                        Rect startR = new Rect(0, 0, 0, h);
                        Rect endR = new Rect(0, 0, w, h);
                        tvCaption.setClipBounds(startR);
                        wipeAnimator = ValueAnimator.ofObject(new RectEvaluator(), startR, endR);
                        wipeAnimator.setDuration(500);
                        wipeAnimator.addUpdateListener(a -> tvCaption.setClipBounds((Rect) a.getAnimatedValue()));
                        wipeAnimator.start();
                    }
                });
                break;
            case "ZOOM_IN":
                tvCaption.setScaleX(0.5f);
                tvCaption.setScaleY(0.5f);
                tvCaption.setAlpha(0f);
                tvCaption.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(420).start();
                break;
            case "ZOOM_OUT":
                tvCaption.setScaleX(1.5f);
                tvCaption.setScaleY(1.5f);
                tvCaption.setAlpha(0f);
                tvCaption.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(420).start();
                break;
            case "FADE_IN":
                tvCaption.setAlpha(0f);
                tvCaption.animate().alpha(1f).setDuration(550).start();
                break;
            case "DROP_BOUNCE":
                tvCaption.setTranslationY(-95f);
                tvCaption.animate().translationY(0f)
                        .setInterpolator(new BounceInterpolator()).setDuration(620).start();
                break;
            case "TILT_SWING":
                tvCaption.setRotation(-12f);
                tvCaption.animate().rotation(0f).setDuration(420).start();
                break;
            case "PULSE_BEAT": {
                ObjectAnimator px = ObjectAnimator.ofFloat(tvCaption, "scaleX", 1f, 1.15f, 1f);
                ObjectAnimator py = ObjectAnimator.ofFloat(tvCaption, "scaleY", 1f, 1.15f, 1f);
                px.setRepeatCount(1);
                py.setRepeatCount(1);
                AnimatorSet set = new AnimatorSet();
                set.playTogether(px, py);
                set.setDuration(340);
                set.start();
                break;
            }
            case "SHAKE_HIT": {
                ObjectAnimator sh = ObjectAnimator.ofFloat(tvCaption, "rotation", 0f, -5f, 5f, -3f, 3f, 0f);
                sh.setDuration(420);
                sh.start();
                break;
            }
            case "FLOAT_SWAY": {
                ObjectAnimator fl = ObjectAnimator.ofFloat(tvCaption, "translationY", 0f, -10f, 0f);
                fl.setRepeatCount(1);
                fl.setDuration(500);
                fl.start();
                break;
            }
            case "HIGHLIGHT_FLASH": {
                ObjectAnimator al = ObjectAnimator.ofFloat(tvCaption, "alpha", 0.35f, 1f);
                al.setDuration(300);
                al.start();
                break;
            }
            case "FADE_OUT":
                tvCaption.animate().alpha(0.35f).setDuration(450).start();
                break;
            case "SLIDE_OUT":
                tvCaption.animate().translationY(35f).setDuration(400).start();
                break;
            case "SHRINK_OUT":
                tvCaption.animate().scaleX(0.85f).scaleY(0.85f).setDuration(380).start();
                break;
            default:
                break;
        }
    }

    private void bringControlsToFront() {
        if (ivReactionPhoto != null && ivReactionPhoto.getVisibility() == View.VISIBLE) {
            ivReactionPhoto.setTranslationZ(15f);
            ivReactionPhoto.bringToFront();
        }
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
        selectedVideoUri = uri;
        activeSegment = null;
        videoView.setVideoURI(uri);
        videoView.seekTo(100);
        btnPlayPause.setImageResource(android.R.drawable.ic_media_play);
        bringControlsToFront();
    }

    private void setupDraggableCaption() {
        tvCaption.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    capDX = view.getX() - event.getRawX();
                    capDY = view.getY() - event.getRawY();
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float nx = event.getRawX() + capDX;
                    float ny = event.getRawY() + capDY;
                    view.setX(nx);
                    view.setY(ny);
                    placementController.saveGlobalCaptionPosition(nx, ny);
                    if (activeSegment != null) {
                        placementController.saveSegmentPosition(activeSegment.id, nx, ny);
                    }
                    return true;

                default:
                    return false;
            }
        });
    }

    private void setupDraggableReactionPhoto() {
        if (ivReactionPhoto == null) return;
        ivReactionPhoto.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    imgDX = view.getX() - event.getRawX();
                    imgDY = view.getY() - event.getRawY();
                    return true;

                case MotionEvent.ACTION_MOVE:
                    float nx = event.getRawX() + imgDX;
                    float ny = event.getRawY() + imgDY;
                    view.setX(nx);
                    view.setY(ny);
                    placementController.saveReactionImagePosition(nx, ny);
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
