package com.zutnik.mic2bluetoothaec;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.*;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {
    private static final int REQ = 42;
    private AudioLoopback loopback;
    private Switch lowLatency;
    private TextView status;
    private TextView output;
    private Button mic;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loopback = new AudioLoopback(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(48, 64, 48, 48);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        TextView title = new TextView(this);
        title.setText("Mic2Bluetooth AEC");
        title.setTextSize(28);
        title.setTextColor(Color.BLACK);
        root.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView desc = new TextView(this);
        desc.setText("Phone microphone → Bluetooth speaker\nAEC + Noise Suppression + AGC");
        desc.setGravity(Gravity.CENTER);
        desc.setPadding(0, 20, 0, 30);
        root.addView(desc);

        lowLatency = new Switch(this);
        lowLatency.setText("Low latency SCO/HFP mode");
        root.addView(lowLatency);

        output = new TextView(this);
        output.setPadding(0, 24, 0, 24);
        root.addView(output);

        mic = new Button(this);
        mic.setText("START MICROPHONE");
        mic.setTextSize(18);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 180);
        root.addView(mic, bp);

        status = new TextView(this);
        status.setText("Idle");
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 24, 0, 0);
        root.addView(status);

        TextView note = new TextView(this);
        note.setText("Tip: for normal Bluetooth speakers leave SCO off. A2DP has higher quality but more delay. Echo cancellation depends on the phone audio HAL and works best when the speaker volume is not extreme.");
        note.setPadding(0, 36, 0, 0);
        root.addView(note);

        setContentView(root);
        lowLatency.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (loopback.isRunning()) stopLoopback();
            updateOutput();
        });
        mic.setOnClickListener(v -> {
            if (loopback.isRunning()) stopLoopback(); else ensurePermissionAndStart();
        });
        updateOutput();
    }

    private void ensurePermissionAndStart() {
        boolean micMissing = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED;
        boolean btMissing = lowLatency.isChecked() && ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED;
        if (micMissing || btMissing) {
            if (lowLatency.isChecked()) ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.BLUETOOTH_CONNECT}, REQ);
            else ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.RECORD_AUDIO}, REQ);
        } else startLoopback();
    }

    private void startLoopback() {
        AudioLoopback.Mode mode = lowLatency.isChecked() ? AudioLoopback.Mode.SCO_LOW_LATENCY : AudioLoopback.Mode.A2DP_HIGH_QUALITY;
        status.setText("Starting…");
        loopback.start(mode, message -> runOnUiThread(() -> {
            status.setText("Error: " + message);
            mic.setText("START MICROPHONE");
        }));
        mic.setText("STOP MICROPHONE");
        status.setText("Running • AEC + NS + AGC requested");
    }

    private void stopLoopback() {
        loopback.stop();
        mic.setText("START MICROPHONE");
        status.setText("Idle");
    }

    @Override protected void onStop() {
        super.onStop();
        stopLoopback();
    }

    private void updateOutput() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        AudioDeviceInfo match = null;
        for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            if (lowLatency.isChecked()) {
                if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) { match = d; break; }
            } else if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || d.getType() == AudioDeviceInfo.TYPE_BLE_SPEAKER || d.getType() == AudioDeviceInfo.TYPE_BLE_HEADSET) {
                match = d; break;
            }
        }
        output.setText(match == null ? "Bluetooth output: not detected" : "Bluetooth output: " + match.getProductName());
    }

    @Override public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ) {
            boolean ok = true;
            for (int r : grantResults) if (r != PackageManager.PERMISSION_GRANTED) ok = false;
            if (ok) startLoopback(); else status.setText("Microphone/Bluetooth permission denied");
        }
    }
}
