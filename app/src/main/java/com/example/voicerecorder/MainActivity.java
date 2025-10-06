package com.example.voicerecorder;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_AUDIO = 100;
    private static final int REQ_POST_NOTIF = 101;

    private TextView statusText;
    private TextView timerText;
    private Handler handler;
    private long startMs = 0L;
    private boolean isRecording = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.statusText);
        timerText = findViewById(R.id.timerText);
        Button btnStart = findViewById(R.id.btnStart);
        Button btnStop = findViewById(R.id.btnStop);
        Button btnSettings = findViewById(R.id.btnSettings);

        handler = new Handler(Looper.getMainLooper());

        btnStart.setOnClickListener(v -> tryStartRecording());
        btnStop.setOnClickListener(v -> stopRecording());
        btnSettings.setOnClickListener(v -> {
            Intent i = new Intent(MainActivity.this, SettingsActivity.class);
            startActivity(i);
        });

        showFolderSummary();
    }

    private void showFolderSummary() {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        String uri = sp.getString("pref_output_dir", null);
        TextView folderText = findViewById(R.id.folderText);
        if (uri == null) {
            folderText.setText("Папка: внутренняя (Music/ в памяти приложения)");
        } else {
            folderText.setText("Папка (SAF): " + Uri.parse(uri).toString());
        }
    }

    private void tryStartRecording() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIF);
            return;
        }
        startRecording();
    }

    private void startRecording() {
        Intent start = new Intent(this, RecordingService.class);
        start.setAction(RecordingService.ACTION_START);
        ContextCompat.startForegroundService(this, start);
        isRecording = true;
        statusText.setText("Идёт запись...");
        startMs = System.currentTimeMillis();
        handler.post(tick);
    }

    private void stopRecording() {
        Intent stop = new Intent(this, RecordingService.class);
        stop.setAction(RecordingService.ACTION_STOP);
        ContextCompat.startForegroundService(this, stop);
        isRecording = false;
        statusText.setText("Остановлено");
        handler.removeCallbacks(tick);
        timerText.setText("00:00");
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!isRecording) return;
            long sec = (System.currentTimeMillis() - startMs) / 1000L;
            long mm = sec / 60;
            long ss = sec % 60;
            timerText.setText(String.format("%02d:%02d", mm, ss));
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_AUDIO || requestCode == REQ_POST_NOTIF) {
            boolean allGranted = true;
            for (int r : grantResults) if (r != PackageManager.PERMISSION_GRANTED) allGranted = false;
            if (allGranted) startRecording();
        }
    }
}
