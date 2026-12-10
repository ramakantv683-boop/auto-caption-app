package com.example.autocaption;

import android.content.Context;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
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

    public static void transcribeUri(
            Context context,
            Uri mediaUri,
            String apiKey,
            String languageHint,
            Callback callback
    ) {
        boolean preferHinglish = (languageHint == null || !"en".equalsIgnoreCase(languageHint.trim()));
        transcribeUri(context, mediaUri, apiKey, languageHint, preferHinglish, callback);
    }

    public static void transcribeUri(
            Context context,
            Uri mediaUri,
            String apiKey,
            String languageHint,
            boolean preferHinglish,
            Callback callback
    ) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            callback.onError("GROQ_API_KEY set nahi hai");
            return;
        }
        if (mediaUri == null) {
            callback.onError("Pehle koi video chunein");
            return;
        }

        new Thread(() -> {
            File extractedAudio = null;
            File fallbackFile = null;
            HttpURLConnection conn = null;
            try {
                extractedAudio = extractAudioToTempFile(context, mediaUri);
                File uploadFile;

                if (extractedAudio != null && extractedAudio.exists() && extractedAudio.length() > 0) {
                    uploadFile = extractedAudio;
                } else {
                    fallbackFile = copyUriToTempFile(context, mediaUri);
                    if (fallbackFile == null || !fallbackFile.exists() || fallbackFile.length() == 0) {
                        callback.onError("Video ya audio file padh nahi payi");
                        return;
                    }
                    uploadFile = fallbackFile;
                }

                if (uploadFile.length() > 25L * 1024L * 1024L) {
                    callback.onError("Audio 25 MB se bada hai, thoda chhota video chunein");
                    return;
                }

                String boundary = "----GroqBoundary" + System.currentTimeMillis();
                URL url = new URL(ENDPOINT);
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setDoInput(true);
                conn.setConnectTimeout(30000);
                conn.setReadTimeout(120000);
                conn.setRequestProperty("Authorization", "Bearer " + apiKey.trim());
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);

                try (DataOutputStream out = new DataOutputStream(conn.getOutputStream())) {
                    writeFormField(out, boundary, "model", MODEL);
                    writeFormField(out, boundary, "response_format", "verbose_json");

                    if (preferHinglish) {
                        writeFormField(
                                out,
                                boundary,
                                "prompt",
                                "Aaj ka din bahut acha hai, tum kahan ja rahe ho? Sab kuch mast chal raha hai bro!"
                        );
                    } else if (languageHint != null && !languageHint.trim().isEmpty()) {
                        writeFormField(out, boundary, "language", languageHint.trim());
                    }

                    out.writeBytes("--" + boundary + "\r\n");
                    out.writeBytes("Content-Disposition: form-data; name=\"file\"; filename=\"" + uploadFile.getName() + "\"\r\n");
                    out.writeBytes("Content-Type: application/octet-stream\r\n\r\n");

                    try (FileInputStream fis = new FileInputStream(uploadFile)) {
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
                deleteQuietly(extractedAudio);
                deleteQuietly(fallbackFile);
            }
        }).start();
    }

    private static File extractAudioToTempFile(Context context, Uri uri) {
        MediaExtractor extractor = null;
        MediaMuxer muxer = null;
        File outFile = null;
        try {
            extractor = new MediaExtractor();
            extractor.setDataSource(context, uri, null);

            int audioTrackIndex = -1;
            MediaFormat audioFormat = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrackIndex = i;
                    audioFormat = format;
                    break;
                }
            }

            if (audioTrackIndex < 0 || audioFormat == null) {
                return null;
            }

            extractor.selectTrack(audioTrackIndex);
            String mime = audioFormat.getString(MediaFormat.KEY_MIME);
            String ext = (mime != null && mime.contains("opus")) ? ".ogg" : ".m4a";
            outFile = new File(context.getCacheDir(), "groq_audio_" + System.currentTimeMillis() + ext);

            int muxerFormat = (".ogg".equals(ext))
                    ? MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG
                    : MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4;

            muxer = new MediaMuxer(outFile.getAbsolutePath(), muxerFormat);
            int dstTrack = muxer.addTrack(audioFormat);
            muxer.start();

            ByteBuffer buffer = ByteBuffer.allocate(256 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            while (true) {
                info.offset = 0;
                info.size = extractor.readSampleData(buffer, 0);
                if (info.size < 0) {
                    break;
                }
                info.presentationTimeUs = extractor.getSampleTime();
                info.flags = extractor.getSampleFlags();
                muxer.writeSampleData(dstTrack, buffer, info);
                extractor.advance();
            }

            muxer.stop();
            return outFile;
        } catch (Exception ignored) {
            deleteQuietly(outFile);
            return null;
        } finally {
            try {
                if (muxer != null) muxer.release();
            } catch (Exception ignored) {}
            try {
                if (extractor != null) extractor.release();
            } catch (Exception ignored) {}
        }
    }

    private static void deleteQuietly(File f) {
        if (f != null && f.exists()) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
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
