package com.example.autocaption;

import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.VideoView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

public class MainActivity extends AppCompatActivity {

    private VideoView videoView;
    private TextView tvCaption;
    private TextView tvTime;
    private Button btnPickVideo;
    private Button btnPlayPause;

    private float dX = 0f;
    private float dY = 0f;

    // Sample timing: 0 sec se 5 sec tak caption dikhega
    private final long captionStartMs = 0L;
    private final long captionEndMs = 5000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeUpdater = new Runnable() {
        @Override
        public void run() {
            if (videoView != null) {
                long currentPos = videoView.getCurrentPosition();
                tvTime.setText(String.format("%.1fs", currentPos / 1000f));

                if (currentPos >= captionStartMs && currentPos <= captionEndMs) {
                    tvCaption.setVisibility(View.VISIBLE);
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
        btnPickVideo = findViewById(R.id.btnPickVideo);
        btnPlayPause = findViewById(R.id.btnPlayPause);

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

    private void loadVideo(Uri uri) {
        videoView.setVideoURI(uri);
        videoView.seekTo(100);
        btnPlayPause.setText("Play");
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
