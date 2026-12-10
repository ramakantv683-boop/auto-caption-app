package com.example.autocaption;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public class GroqTranscriber {

    public static class SegmentResult {
        public final String text;
        public final long startMs;
        public final long endMs;

        public SegmentResult(String text, long startMs, long endMs) {
            this.text = text;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    public interface Callback {
        void onSuccess(List<SegmentResult> segments);
        void onError(String message);
    }

    private static final String ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions";
    private static final String MODEL = "whisper-large-v3-turbo";

    public static void transcribeUri(Context context, Uri mediaUri, String apiKey, String languageHint, Callback callback) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            callback.onError("GROQ_API_KEY set nahi hai");
            return;
        }
        if (mediaUri == null) {
            callback.onError("Pehle koi video chunein");
            return;
        }

        new Thread(() -> {
            File tempFile = null;
            HttpURLConnection conn = null;
            try {
                tempFile = copyUriToTempFile(context, mediaUri);
                if (tempFile == null || !tempFile.exists() || tempFile.length() == 0) {
                    callback.onError("Video file padh nahi payi");
                    return;
                }

                if (tempFile.length() > 25L * 1024L * 1024L) {
                    callback.onError("File 25 MB se badi hai");
                    return;
                }

                String boundary = "----GroqBoundary" + System.currentTimeMillis();
                URL url = new URL(ENDPOINT);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setDoInput(true);
                conn.setConnectTimeout(30000);
                conn.setReadTimeout(90000);
                conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

                try (DataOutputStream out = new DataOutputStream(conn.getOutputStream())) {
                    writeFormField(out, boundary, "model", MODEL);
                    writeFormField(out, boundary, "response_format", "verbose_json");
                    if (languageHint != null && !languageHint.trim().isEmpty()) {
                        writeFormField(out, boundary, "language", languageHint.trim());
                    }

                    out.writeBytes("--" + boundary + "\r\n");
                    out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"" + tempFile.getName() + "\"\r\n");
                    out.writeBytes("Content-Type: application/octet-stream\r\n\r\n");

                    try (InputStream fis = context.getContentResolver().openInputStream(mediaUri)) {
                        if (fis == null) {
                            callback.onError("Media stream khul nahi paaya");
                            return;
                        }
                        byte[] buf = new byte[8192];
                        int read;
                        while ((read = fis.read(buf)) != -1) {
                            out.write(buf, 0, read);
                        }
                    }
                    out.writeBytes("\r\n");
                    out.writeBytes("--" + boundary + "--\r\n");
                    out.flush();
                }

                int code = conn.getResponseCode();
                InputStream respStream = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                StringBuilder sb = new StringBuilder();
                if (respStream != null) {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(respStream, StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            sb.append(line);
                        }
                    }
                }

                String body = sb.toString();
                if (code < 200 || code >= 300) {
                    callback.onError("API Error (" + code + "): " + body);
                    return;
                }

                List<SegmentResult> parsed = parseSegments(body);
                if (parsed.isEmpty()) {
                    callback.onError("Audio mein koi caption nahi mila");
                } else {
                    callback.onSuccess(parsed);
                }
            } catch (Exception e) {
                callback.onError("Network/Error: " + e.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
                if (tempFile != null && tempFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    tempFile.delete();
                }
            }
        }).start();
    }

    private static void writeFormField(DataOutputStream out, String boundary, String name, String value) throws Exception {
        out.writeBytes("--" + boundary + "\r\n");
        out.writeBytes("Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n");
        out.write(value.getBytes(StandardCharsets.UTF_8));
        out.writeBytes("\r\n");
    }

    private static File copyUriToTempFile(Context context, Uri uri) {
        try {
            File outFile = new File(context.getCacheDir(), "groq_upload_" + System.currentTimeMillis() + ".mp4");
            try (InputStream in = context.getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(outFile)) {
                if (in == null) return null;
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) {
                    out.write(buf, 0, len);
                }
            }
            return outFile;
        } catch (Exception e) {
            return null;
        }
    }

    private static List<SegmentResult> parseSegments(String jsonStr) throws Exception {
        List<SegmentResult> list = new ArrayList<>();
        JSONObject root = new JSONObject(jsonStr);
        JSONArray segments = root.optJSONArray("segments");

        if (segments != null && segments.length() > 0) {
            for (int i = 0; i < segments.length(); i++) {
                JSONObject seg = segments.getJSONObject(i);
                String text = seg.optString("text", "").trim();
                if (text.isEmpty()) continue;
                double startSec = seg.optDouble("start", 0.0);
                double endSec = seg.optDouble("end", startSec + 2.5);
                long startMs = Math.max(0L, Math.round(startSec * 1000.0));
                long endMs = Math.max(startMs + 500L, Math.round(endSec * 1000.0));
                list.add(new SegmentResult(text, startMs, endMs));
            }
        } else {
            String fullText = root.optString("text", "").trim();
            if (!fullText.isEmpty()) {
                list.add(new SegmentResult(fullText, 0L, 10000L));
            }
        }
        return list;
    }
}
