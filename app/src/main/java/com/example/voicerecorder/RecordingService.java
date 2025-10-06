package com.example.voicerecorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Environment;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.documentfile.provider.DocumentFile;
import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class RecordingService extends Service {

    public static final String ACTION_START = "com.example.voicerecorder.START";
    public static final String ACTION_STOP  = "com.example.voicerecorder.STOP";
    private static final String CHANNEL_ID  = "recorder_channel";

    private MediaRecorder recorder;
    private boolean recording = false;

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return new Binder();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_START.equals(action)) {
                startRecordingInternal();
            } else if (ACTION_STOP.equals(action)) {
                stopRecordingInternal();
            }
        }
        return START_STICKY;
    }

    private void startRecordingInternal() {
        if (recording) return;
        createChannel();

        PendingIntent stopPi = PendingIntent.getService(
                this, 1,
                new Intent(this, RecordingService.class).setAction(ACTION_STOP),
                Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_IMMUTABLE : 0
        );

        Notification notif = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Запись идёт")
                .setContentText("Диктофон работает (Foreground Service)")
                .setSmallIcon(R.mipmap.ic_launcher)
                .setOngoing(true)
                .addAction(new NotificationCompat.Action(0, "Стоп", stopPi))
                .build();

        startForeground(1, notif);

        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        String dirUriStr = sp.getString("pref_output_dir", null);
        String durationStr = sp.getString("pref_max_duration_min", "60");
        int minutes = 60;
        try { minutes = Math.max(1, Integer.parseInt(durationStr)); } catch (Exception ignored) {}

        String time = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        String fileName = "REC_" + time + ".m4a";

        recorder = new MediaRecorder();
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
        recorder.setAudioEncodingBitRate(128000);
        recorder.setAudioSamplingRate(44100);
        recorder.setOnInfoListener((mr, what, extra) -> {
            if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                stopRecordingInternal();
            }
        });
        long maxMs = minutes * 60L * 1000L;
        if (maxMs > Integer.MAX_VALUE) maxMs = Integer.MAX_VALUE;
        recorder.setMaxDuration((int) maxMs);

        try {
            if (dirUriStr != null) {
                Uri tree = Uri.parse(dirUriStr);
                DocumentFile dir = DocumentFile.fromTreeUri(this, tree);
                if (dir == null || !dir.canWrite()) throw new IOException("Нет доступа к выбранной папке");
                DocumentFile out = dir.createFile("audio/mp4", fileName);
                if (out == null) throw new IOException("Не удалось создать файл");
                ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(out.getUri(), "w");
                if (pfd == null) throw new IOException("PFD null");
                recorder.setOutputFile(pfd.getFileDescriptor());
            } else {
                File folder = getExternalFilesDir(Environment.DIRECTORY_MUSIC);
                if (folder != null && !folder.exists()) folder.mkdirs();
                File out = new File(folder, fileName);
                recorder.setOutputFile(out.getAbsolutePath());
            }

            recorder.prepare();
            recorder.start();
            recording = true;
        } catch (Exception e) {
            Log.e("Recorder", "start failed: " + e.getMessage(), e);
            stopForeground(true);
            stopSelf();
        }
    }

    private void stopRecordingInternal() {
        if (!recording) {
            stopForeground(true);
            stopSelf();
            return;
        }
        try {
            recorder.stop();
        } catch (Exception ignored) {}
        try {
            recorder.reset();
            recorder.release();
        } catch (Exception ignored) {}
        recording = false;
        stopForeground(true);
        stopSelf();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, "Voice Recorder", NotificationManager.IMPORTANCE_LOW);
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (recording) stopRecordingInternal();
    }
}
