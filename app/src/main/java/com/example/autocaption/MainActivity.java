package com.example.autocaption;

import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private VideoView videoView;
    private TextView tvCaption;
    private TextView tvTime;
    private View editorPanel;
    private View bottomBar;
    private EditText etCaptionInput;
    private Button btnApplyCaption;
    private Button btnBold;
    private Button btnHighlight;
    private Button btnEmoji;
    private Button btnPickVideo;
    private Button btnPlayPause;

    private float dX = 0f;
    private float dY = 0f;

    private boolean isBold = true;
    private boolean isHighlighted = true;
    private boolean isEmojiOn = true;
    private String baseCaptionText = "Aaj ka din best hai";

    // 0 sec se 30 sec tak caption dikhega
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
        etCaptionInput = findViewById(R.id.etCaptionInput);
        btnApplyCaption = findViewById(R.id.btnApplyCaption);
        btnBold = findViewById(R.id.btnBold);
        btnHighlight = findViewById(R.id.btnHighlight);
        btnEmoji = findViewById(R.id.btnEmoji);
        btnPickVideo = findViewById(R.id.btnPickVideo);
        btnPlayPause = findViewById(R.id.btnPlayPause);

        bringControlsToFront();
        applyCaptionStyle();

        btnApplyCaption.setOnClickListener(v -> {
            String entered = etCaptionInput.getText().toString().trim();
            if (!entered.isEmpty()) {
                baseCaptionText = entered;
                refreshCaptionText();
            }
        });

        btnBold.setOnClickListener(v -> {
            isBold = !isBold;
            applyCaptionStyle();
        });

        btnHighlight.setOnClickListener(v -> {
            isHighlighted = !isHighlighted;
            applyCaptionStyle();
        });

        btnEmoji.setOnClickListener(v -> {
            isEmojiOn = !isEmojiOn;
            btnEmoji.setText(isEmojiOn ? "Emoji: On" : "Emoji: Off");
            refreshCaptionText();
        });

        btnPickVideo.setOnClickListener(v -> pickVideoLauncher.launch("video/*"));

        btnPlayPause.setOnClickListener(v -> {
            if (videoView.isPlaying()) {
                videoView.pause();
                btnPlayPause.setText("Play");
            } else {
                videoView.start();
                btnPlayPause.setText("Pause");
            }
        });

        setupDraggableCaption();
        handler.post(timeUpdater);
    }

    private void refreshCaptionText() {
        String finalText = isEmojiOn ? baseCaptionText + " 🔥" : baseCaptionText;
        tvCaption.setText(finalText);
        bringControlsToFront();
    }

    private void applyCaptionStyle() {
        tvCaption.setTypeface(null, isBold ? Typeface.BOLD : Typeface.NORMAL);
        btnBold.setText(isBold ? "Bold: On" : "Bold: Off");

        if (isHighlighted) {
            tvCaption.setBackgroundColor(Color.parseColor("#DD000000"));
            tvCaption.setTextColor(Color.parseColor("#FFFF00"));
            btnHighlight.setText("Highlight: On");
        } else {
            tvCaption.setBackgroundColor(Color.TRANSPARENT);
            tvCaption.setTextColor(Color.WHITE);
            btnHighlight.setText("Highlight: Off");
        }
        bringControlsToFront();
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
        handler.removeCallbacks(timeUpdater);
    }
}
