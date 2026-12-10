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

import com.example.autocaption.BuildConfig;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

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
    private boolean isEnglishVoice = false;
    private boolean isSyncingText = false;
    private boolean isGeneratingAutoCc = false;
    private Uri selectedVideoUri = null;
    private String baseCaptionText = "aah ka din mere liye bahut jada acch h";
    private String currentAnim = "NONE";
    private Typeface currentFont = Typeface.DEFAULT;
    private final List<CharStyle> charStyles = new ArrayList<>();
    private final List<CaptionSegment> captionSegments = new ArrayList<>();
    private CaptionSegment activeSegment = null;
    private ValueAnimator wipeAnimator;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeUpdater = new Runnable() {
        @Override
        public void run() {
            if (videoView != null && tvTime != null && tvCaption != null) {
                long currentPos = videoView.getCurrentPosition();
                tvTime.setText(String.format("%.1fs", currentPos / 1000f));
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

        baseCaptionText = etCaptionInput.getText().toString();
        setBothTextInputs(baseCaptionText);
        syncCharStylesLength(baseCaptionText.length());
        tvCaption.setTypeface(currentFont);
        bringControlsToFront();
        renderSpannedCaption();
        updateSelectionStatus();

        captionSegments.add(new CaptionSegment(baseCaptionText, 0L, 30000L));
        refreshTimelineUI();

        setupDockIcons();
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
                if (etStartSec != null) etStartSec.setText(String.format("%.1f", nextStartSec));
                if (etEndSec != null) etEndSec.setText(String.format("%.1f", nextEndSec));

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
            String label = String.format("#%d [%.1fs - %.1fs]: %s",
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
                if (etStartSec != null) etStartSec.setText(String.format("%.1f", seg.startMs / 1000f));
                if (etEndSec != null) etEndSec.setText(String.format("%.1f", seg.endMs / 1000f));
                syncCharStylesLength(baseCaptionText.length());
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
                syncCharStylesLength(baseCaptionText.length());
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
            String langHint = isEnglishVoice ? "en" : "hi";

            isGeneratingAutoCc = true;
            Toast.makeText(this, "Audio se captions ban rahe hain...", Toast.LENGTH_SHORT).show();

            GroqTranscriber.transcribeUri(this, selectedVideoUri, apiKey, langHint, new GroqTranscriber.Callback() {
                @Override
                public void onSuccess(List<GroqTranscriber.SegmentResult> segments) {
                    runOnUiThread(() -> {
                        isGeneratingAutoCc = false;
                        captionSegments.clear();
                        for (GroqTranscriber.SegmentResult s : segments) {
                            captionSegments.add(new CaptionSegment(s.text, s.startMs, s.endMs));
                        }
                        refreshTimelineUI();

                        CaptionSegment first = captionSegments.get(0);
                        setBothTextInputs(first.text);
                        if (etStartSec != null) etStartSec.setText(String.format("%.1f", first.startMs / 1000f));
                        if (etEndSec != null) etEndSec.setText(String.format("%.1f", first.endMs / 1000f));
                        syncCharStylesLength(baseCaptionText.length());
                        renderSpannedCaption();
                        tvCaption.setVisibility(View.VISIBLE);
                        tvCaption.bringToFront();

                        if (videoView != null && !videoView.isPlaying()) {
                            videoView.start();
                            btnPlayPause.setImageResource(android.R.drawable.ic_media_pause);
                        }
                        Toast.makeText(MainActivity.this, segments.size() + " captions add ho gaye!", Toast.LENGTH_SHORT).show();
                    });
                }

                @Override
                public void onError(String message) {
                    runOnUiThread(() -> {
                        isGeneratingAutoCc = false;
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                    });
                }
            });
        });

        iconVoiceMic.setOnClickListener(v -> {
            highlightDockIcon(v);
            startSpeechRecognition("Bolien...");
        });

        iconLang.setOnClickListener(v -> {
            highlightDockIcon(v);
            isEnglishVoice = !isEnglishVoice;
            if (isEnglishVoice) {
                if (tvIconLangLabel != null) tvIconLangLabel.setText("EN");
                if (tvVoiceHint != null) tvVoiceHint.setText("English");
            } else {
                if (tvIconLangLabel != null) tvIconLangLabel.setText("HI/EN");
                if (tvVoiceHint != null) tvVoiceHint.setText("HI/Hinglish");
            }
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
        if (isEnglishVoice) {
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
            if (!charStyles.
