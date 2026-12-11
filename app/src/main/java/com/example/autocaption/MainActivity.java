package com.example.autocaption;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.RectEvaluator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.BounceInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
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
        String text;
        long startMs;
        long endMs;

        CaptionSegment(String text, long startMs, long endMs) {
            this.text = text;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    private VideoView videoView;
    private TextView tvCaption;
    private TextView tvTime;
    private TextView tvSelectionStatus;
    private TextView tvVoiceHint;
    private TextView tvIconLangLabel;
    private TextView tvIconEmojiLabel;
    private LinearLayout timelineListContainer;

    private View editorPanel;
    private View bottomBar;
    private View panelCaptionInput;
    private View panelHighlight;
    private View panelColour;
    private View panelFont;
    private View panelAnimation;
    private View panelTemplate;

    private View iconPickVideo;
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
    private ImageButton btnPlayPause;

    private float dX = 0f;
    private float dY = 0f;

    private boolean isEmojiOn = true;
    private int langModeIndex = 0; // 0 = HINGLISH, 1 = HINDI, 2 = EN
    private boolean isSyncingText = false;
    private boolean isGeneratingAutoCc = false;
    private Uri selectedVideoUri = null;
    private String baseCaptionText = "aaj ka din mere liye bahut jada acch h";
    private String currentAnim = "POP";
    private String currentTemplate = "LINE_BY_LINE";
    private Typeface currentFont = Typeface.DEFAULT;
    private final List<CharStyle> charStyles = new ArrayList<>();
    private final List<CaptionSegment> captionSegments = new ArrayList<>();
    private final List<GroqTranscriber.SegmentResult> lastRawSegments = new ArrayList<>();
    private CaptionSegment activeSegment = null;
    private ValueAnimator wipeAnimator;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeUpdater = new Runnable() {
        @Override
        public void run() {
            if (videoView != null && tvTime != null && tvCaption != null) {
                long currentPos = Math.max(0L, videoView.getCurrentPosition());
                tvTime.setText(String.format(Locale.US, "%.1fs", currentPos / 1000f));
                syncCaptionWithTime(currentPos);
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
                            setBothTextInputs(spokenText);
                            charStyles.clear();
                            syncCharStylesLength(baseCaptionText.length());
                            applySmartFocusHighlight(baseCaptionText, true);
                            renderSpannedCaption();
                            updateSelectionStatus();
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

        videoView = findViewById(R.id.videoView);
        tvCaption = findViewById(R.id.tvCaption);
        tvTime = findViewById(R.id.tvTime);
        tvSelectionStatus = findViewById(R.id.tvSelectionStatus);
        tvVoiceHint = findViewById(R.id.tvVoiceHint);
        tvIconLangLabel = findViewById(R.id.tvIconLangLabel);
        tvIconEmojiLabel = findViewById(R.id.tvIconEmojiLabel);
        timelineListContainer = findViewById(R.id.timelineListContainer);

        editorPanel = findViewById(R.id.editorPanel);
        bottomBar = findViewById(R.id.bottomBar);
        panelCaptionInput = findViewById(R.id.panelCaptionInput);
        panelHighlight = findViewById(R.id.panelHighlight);
        panelColour = findViewById(R.id.panelColour);
        panelFont = findViewById(R.id.panelFont);
        panelAnimation = findViewById(R.id.panelAnimation);
        panelTemplate = findViewById(getResources().getIdentifier("panelTemplate", "id", getPackageName()));

        iconPickVideo = findViewById(R.id.iconPickVideo);
        iconCaptionText = findViewById(R.id.iconCaptionText);
        iconAutoCaption = findViewById(R.id.iconAutoCaption);
        iconVoiceMic = findViewById(R.id.iconVoiceMic);
        iconLang = findViewById(R.id.iconLang);
        iconHighlight = findViewById(R.id.iconHighlight);
        iconColour = findViewById(R.id.iconColour);
        iconFont = findViewById(R.id.iconFont);
        iconAnim = findViewById(R.id.iconAnim);
        iconEmoji = findViewById(R.id.iconEmoji);
        iconTemplate = findViewById(getResources().getIdentifier("iconTemplate", "id", getPackageName()));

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
        btnPlayPause = findViewById(R.id.btnPlayPause);

        setupVideoListeners();

        baseCaptionText = etCaptionInput.getText().toString();
        setBothTextInputs(baseCaptionText);
        syncCharStylesLength(baseCaptionText.length());
        applySmartFocusHighlight(baseCaptionText, true);
        tvCaption.setTypeface(currentFont);
        updateLanguageLabels();
        bringControlsToFront();
        renderSpannedCaption();
        updateSelectionStatus();

        captionSegments.add(new CaptionSegment(baseCaptionText, 0L, 300000L));
        refreshTimelineUI();

        setupDockIcons();
        setupTemplateButtons();
        setupSelectionButtons();

        TextWatcher sharedWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (isSyncingText) return;
                isSyncingText = true;
                String newText = s.toString();
                baseCaptionText = newText;
                if (etCaptionInput != null && !newText.equals(etCaptionInput.getText().toString())) {
                    etCaptionInput.setText(newText);
                }
                if (etStyleText != null && !newText.equals(etStyleText.getText().toString())) {
                    etStyleText.setText(newText);
                }
                isSyncingText = false;
                syncCharStylesLength(baseCaptionText.length());
                renderSpannedCaption();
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
                setBothTextInputs(entered);
                captionSegments.clear();
                captionSegments.add(new CaptionSegment(entered, range[0], range[1]));
                refreshTimelineUI();
                syncCharStylesLength(baseCaptionText.length());
                applySmartFocusHighlight(baseCaptionText, true);
                renderSpannedCaption();
                playSelectedAnimation();
            }
        });

        if (btnAddTimelineLine != null) {
            btnAddTimelineLine.setOnClickListener(v -> {
                String entered = etCaptionInput.getText().toString().trim();
                if (entered.isEmpty()) {
                    Toast.makeText(this, "Pehle caption text likhein", Toast.LENGTH_SHORT).show();
                    return;
                }
                long[] range = parseStartEndMs();
                captionSegments.add(new CaptionSegment(entered, range[0], range[1]));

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
        setupAnimationButtons();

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
        handler.post(timeUpdater);
    }

    private void setupVideoListeners() {
        if (videoView == null) return;
        videoView.setOnPreparedListener(mp -> {
            mp.setLooping(false);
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

    private String pickContextualEmoji(String text) {
        if (text == null || text.trim().isEmpty()) return "✨";
        String lower = text.toLowerCase(Locale.ROOT);

        if (lower.contains("music") || lower.contains("song") || lower.contains("gaana") || lower.contains("beat") || lower.contains("muzik")) {
            return "🎵";
        }
        if (lower.contains("neend") || lower.contains("sojao") || lower.contains("sleep") || lower.contains("raat") || lower.contains("3:00") || lower.contains("night")) {
            return "🌙";
        }
        if (lower.contains("love") || lower.contains("dil") || lower.contains("pyaar") || lower.contains("miss") || lower.contains("heart")) {
            return "❤️";
        }
        if (lower.contains("acch") || lower.contains("acha") || lower.contains("mast") || lower.contains("best") || lower.contains("great") || lower.contains("अच्छा") || lower.contains("fire")) {
            return "🔥";
        }
        if (lower.contains("has") || lower.contains("laugh") || lower.contains("joke") || lower.contains("funny") || lower.contains("lol")) {
            return "😂";
        }
        if (lower.contains("sad") || lower.contains("dukhi") || lower.contains("rona") || lower.contains("dard") || lower.contains("cry")) {
            return "😔";
        }
        if (lower.contains("goal") || lower.contains("mehnat") || lower.contains("focus") || lower.contains("sapna") || lower.contains("work") || lower.contains("life")) {
            return "🎯";
        }
        if (lower.contains("din") || lower.contains("subah") || lower.contains("morning") || lower.contains("day")) {
            return "☀️";
        }
        return "⚡";
    }

    private void applySmartFocusHighlight(String text, boolean withBackground) {
        syncCharStylesLength(text.length());
        for (CharStyle cs : charStyles) {
            cs.bold = false;
            cs.bg = false;
            cs.color = null;
        }
        if (text.isEmpty()) return;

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
            if (len >= 3 && len > bestLen) {
                bestLen = len;
                bestStart = start;
                bestEnd = end;
            }
        }

        if (bestStart >= 0 && bestEnd > bestStart) {
            for (int k = bestStart; k < bestEnd; k++) {
                charStyles.get(k).bold = true;
                charStyles.get(k).color = Color.parseColor("#FFFF00");
                if (withBackground) {
                    charStyles.get(k).bg = true;
                }
            }
        } else {
            for (int k = 0; k < n; k++) {
                if (!Character.isWhitespace(text.charAt(k))) {
                    charStyles.get(k).bold = true;
                    charStyles.get(k).color = Color.parseColor("#FFFF00");
                }
            }
        }
    }

    private void rebuildSegmentsFromRaw() {
        if (lastRawSegments.isEmpty()) return;
        captionSegments.clear();

        if ("WORD_BY_WORD".equals(currentTemplate)) {
            for (GroqTranscriber.SegmentResult seg : lastRawSegments) {
                String[] words = seg.text.trim().split("\\s+");
                List<String> validWords = new ArrayList<>();
                for (String w : words) {
                    if (!w.trim().isEmpty()) validWords.add(w.trim());
                }
                if (validWords.isEmpty()) continue;

                long totalDur = Math.max(600L, seg.endMs - seg.startMs);
                long step = totalDur / validWords.size();
                for (int wIdx = 0; wIdx < validWords.size(); wIdx++) {
                    long wStart = seg.startMs + (wIdx * step);
                    long wEnd = (wIdx == validWords.size() - 1) ? seg.endMs : (wStart + Math.max(250L, step));
                    captionSegments.add(new CaptionSegment(validWords.get(wIdx), wStart, wEnd));
                }
            }
        } else {
            for (GroqTranscriber.SegmentResult seg : lastRawSegments) {
                captionSegments.add(new CaptionSegment(seg.text, seg.startMs, seg.endMs));
            }
        }

        refreshTimelineUI();
        if (!captionSegments.isEmpty()) {
            CaptionSegment first = captionSegments.get(0);
            activeSegment = first;
            baseCaptionText = first.text;
            applySmartFocusHighlight(baseCaptionText, "FOCUS_BOX".equals(currentTemplate));
            renderSpannedCaption();
            tvCaption.setVisibility(View.VISIBLE);
            tvCaption.bringToFront();
            playSelectedAnimation();
        }
    }

    private void setupTemplateButtons() {
        bindTemplate("btnTplLineByLine", "LINE_BY_LINE", "SLIDE_UP");
        bindTemplate("btnTplWordByWord", "WORD_BY_WORD", "POP");
        bindTemplate("btnTplFocusBox", "FOCUS_BOX", "ZOOM");
        bindTemplate("btnTplPopBold", "POP_BOLD", "BOUNCE");
    }

    private void bindTemplate(String btnName, String templateCode, String animCode) {
        int id = getResources().getIdentifier(btnName, "id", getPackageName());
        if (id == 0) return;
        Button btn = findViewById(id);
        if (btn != null) {
            btn.setOnClickListener(v -> {
                currentTemplate = templateCode;
                currentAnim = animCode;
                if (!lastRawSegments.isEmpty()) {
                    rebuildSegmentsFromRaw();
                } else {
                    applySmartFocusHighlight(baseCaptionText, "FOCUS_BOX".equals(currentTemplate));
                    renderSpannedCaption();
                    playSelectedAnimation();
                }
                Toast.makeText(this, "Template applied: " + templateCode, Toast.LENGTH_SHORT).show();
            });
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
        if (timelineListContainer == null) return;
        timelineListContainer.removeAllViews();

        for (int i = 0; i < captionSegments.size(); i++) {
            CaptionSegment seg = captionSegments.get(i);
            TextView row = new TextView(this);
            String label = String.format(Locale.US, "#%d [%.1fs - %.1fs]: %s",
                    i + 1, seg.startMs / 1000f, seg.endMs / 1000f, seg.text);
            row.setText(label);
            row.setTextColor(Color.WHITE);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            row.setBackgroundColor(Color.parseColor("#2A2A2A"));
            row.setPadding(8, 6, 8, 6);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(0, 0, 0, 4);
            row.setLayoutParams(lp);

            row.setOnClickListener(v -> {
                setBothTextInputs(seg.text);
                if (etStartSec != null) etStartSec.setText(String.format(Locale.US, "%.1f", seg.startMs / 1000f));
                if (etEndSec != null) etEndSec.setText(String.format(Locale.US, "%.1f", seg.endMs / 1000f));
                if (videoView != null) {
                    videoView.seekTo((int) seg.startMs);
                }
                applySmartFocusHighlight(baseCaptionText, "FOCUS_BOX".equals(currentTemplate));
                renderSpannedCaption();
                tvCaption.setVisibility(View.VISIBLE);
                tvCaption.bringToFront();
                playSelectedAnimation();
            });

            timelineListContainer.addView(row);
        }
    }

    private void syncCaptionWithTime(long currentPos) {
        CaptionSegment matched = null;
        for (CaptionSegment seg : captionSegments) {
            if (currentPos >= seg.startMs && currentPos <= seg.endMs) {
                matched = seg;
                break;
            }
        }

        if (matched != null) {
            tvCaption.setVisibility(View.VISIBLE);
            tvCaption.bringToFront();
            if (activeSegment != matched) {
                activeSegment = matched;
                baseCaptionText = matched.text;
                applySmartFocusHighlight(baseCaptionText, "FOCUS_BOX".equals(currentTemplate));
                renderSpannedCaption();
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

    private void setupDockIcons() {
        iconPickVideo.setOnClickListener(v -> {
            highlightDockIcon(v);
            pickVideoLauncher.launch("video/*");
        });

        iconCaptionText.setOnClickListener(v -> {
            highlightDockIcon(v);
            toggleSubPanel(panelCaptionInput);
        });

        if (iconTemplate != null) {
            iconTemplate.setOnClickListener(v -> {
                highlightDockIcon(v);
                toggleSubPanel(panelTemplate);
            });
        }

        iconAutoCaption.setOnClickListener(v -> {
            highlightDockIcon(v);
            if (isGeneratingAutoCc) {
                Toast.makeText(this, "Auto CC pehle se chal raha hai...", Toast.LENGTH_SHORT).show();
                return;
            }
            if (selectedVideoUri == null) {
                Toast.makeText(this, "Pehle video icon se video chunein", Toast.LENGTH_SHORT).show();
                return;
            }

            String apiKey = BuildConfig.GROQ_API_KEY;
            String langMode = getCurrentLangMode();

            isGeneratingAutoCc = true;
            Toast.makeText(this, "Audio nikaal kar captions ban rahe hain...", Toast.LENGTH_SHORT).show();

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

                                StringBuilder combined = new StringBuilder();
                                for (GroqTranscriber.SegmentResult s : segments) {
                                    combined.append(" ").append(s.text);
                                }
                                String cleanLower = combined.toString()
                                        .replaceAll("[^a-zA-Z0-9\\u0900-\\u097F\\s]", "")
                                        .trim()
                                        .toLowerCase(Locale.ROOT);
                                if (segments.size() == 1 && ("muzik".equals(cleanLower) || "music".equals(cleanLower))) {
                                    Toast.makeText(
                                            MainActivity.this,
                                            "Video mein sirf music/gaana mila, clear speech nahi mili",
                                            Toast.LENGTH_LONG
                                    ).show();
                                }

                                lastRawSegments.clear();
                                lastRawSegments.addAll(segments);
                                rebuildSegmentsFromRaw();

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
        });

        iconVoiceMic.setOnClickListener(v -> {
            highlightDockIcon(v);
            startSpeechRecognition("Bolien...");
        });

        iconLang.setOnClickListener(v -> {
            highlightDockIcon(v);
            langModeIndex = (langModeIndex + 1) % 3;
            updateLanguageLabels();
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
            renderSpannedCaption();
            playSelectedAnimation();
        });
    }

    private void highlightDockIcon(View clicked) {
        if (activeDockIcon != null) {
            activeDockIcon.setBackgroundColor(Color.TRANSPARENT);
            activeDockIcon.animate().scaleX(1f).scaleY(1f).setDuration(140).start();
        }
        activeDockIcon = clicked;
        if (activeDockIcon != null) {
            activeDockIcon.setBackgroundColor(Color.parseColor("#2A2A2A"));
            activeDockIcon.animate().scaleX(1.16f).scaleY(1.16f).setDuration(160).start();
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
            Toast.makeText(this, "Is phone par Speech Recognition service available nahi hai", Toast.LENGTH_LONG).show();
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
        syncCharStylesLength(baseCaptionText.length());
        int[] range = getTargetRange();
        for (int i = range[0]; i < range[1]; i++) {
            charStyles.get(i).color = color;
        }
        renderSpannedCaption();
        bringControlsToFront();
    }

    private void resetStylesOnSelection() {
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
        bindFont(R.id.btnFontSerifBold, Typeface.create(Typeface.SERIF, Typeface.BOLD));
        bindFont(R.id.btnFontSerifItalic, Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        bindFont(R.id.btnFontMono, Typeface.MONOSPACE);
        bindFont(R.id.btnFontMonoBold, Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            bindFont(R.id.btnFontCondensed, Typeface.create("sans-serif-condensed", Typeface.NORMAL));
            bindFont(R.id.btnFontCondensedBold, Typeface.create("sans-serif-condensed", Typeface.BOLD));
            bindFont(R.id.btnFontLight, Typeface.create("sans-serif-light", Typeface.NORMAL));
            bindFont(R.id.btnFontMedium, Typeface.create("sans-serif-medium", Typeface.NORMAL));
            bindFont(R.id.btnFontBlack, Typeface.create("sans-serif-black", Typeface.NORMAL));
            bindFont(R.id.btnFontCasual, Typeface.create("casual", Typeface.NORMAL));
            bindFont(R.id.btnFontCursive, Typeface.create("cursive", Typeface.NORMAL));
        } else {
            bindFont(R.id.btnFontCondensed, Typeface.SANS_SERIF);
            bindFont(R.id.btnFontCondensedBold, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            bindFont(R.id.btnFontLight, Typeface.SANS_SERIF);
            bindFont(R.id.btnFontMedium, Typeface.SANS_SERIF);
            bindFont(R.id.btnFontBlack, Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            bindFont(R.id.btnFontCasual, Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC));
            bindFont(R.id.btnFontCursive, Typeface.create(Typeface.SERIF, Typeface.ITALIC));
        }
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

    private void renderSpannedCaption() {
        syncCharStylesLength(baseCaptionText.length());
        String suffix = isEmojiOn ? (" " + pickContextualEmoji(baseCaptionText)) : "";
        SpannableStringBuilder ssb = new SpannableStringBuilder(baseCaptionText + suffix);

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
