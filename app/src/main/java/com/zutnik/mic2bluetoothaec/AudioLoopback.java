package com.zutnik.mic2bluetoothaec;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.*;
import android.media.audiofx.AcousticEchoCanceler;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;
import android.util.Log;

public class AudioLoopback {
    public enum Mode { A2DP_HIGH_QUALITY, SCO_LOW_LATENCY }
    public interface ErrorCallback { void onError(String message); }

    private final Context context;
    private volatile boolean running = false;
    private Thread thread;
    private int savedAudioMode = AudioManager.MODE_NORMAL;
    private boolean routedComm = false;

    public AudioLoopback(Context context) { this.context = context.getApplicationContext(); }
    public boolean isRunning() { return running; }

    @SuppressLint("MissingPermission")
    public void start(Mode mode, ErrorCallback callback) {
        if (running) return;
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        int sampleRate;
        int source;
        int usage;
        int contentType;

        if (mode == Mode.SCO_LOW_LATENCY) {
            AudioDeviceInfo sco = null;
            for (AudioDeviceInfo d : am.getAvailableCommunicationDevices()) {
                if (d.getType() == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) { sco = d; break; }
            }
            if (sco == null) { callback.onError("No Bluetooth SCO/HFP device found"); return; }
            savedAudioMode = am.getMode();
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            if (!am.setCommunicationDevice(sco)) {
                am.setMode(savedAudioMode);
                callback.onError("Could not route to Bluetooth SCO");
                return;
            }
            routedComm = true;
            sampleRate = 16000;
            source = MediaRecorder.AudioSource.VOICE_COMMUNICATION;
            usage = AudioAttributes.USAGE_VOICE_COMMUNICATION;
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH;
        } else {
            sampleRate = 44100;
            source = MediaRecorder.AudioSource.VOICE_COMMUNICATION;
            usage = AudioAttributes.USAGE_MEDIA;
            contentType = AudioAttributes.CONTENT_TYPE_SPEECH;
        }

        running = true;
        thread = new Thread(() -> {
            int inChannel = AudioFormat.CHANNEL_IN_MONO;
            int outChannel = AudioFormat.CHANNEL_OUT_MONO;
            int encoding = AudioFormat.ENCODING_PCM_16BIT;
            int minIn = AudioRecord.getMinBufferSize(sampleRate, inChannel, encoding);
            int minOut = AudioTrack.getMinBufferSize(sampleRate, outChannel, encoding);
            if (minIn <= 0 || minOut <= 0) {
                running = false; cleanupRouting(); callback.onError("Unsupported audio config"); return;
            }
            int bufferSize = Math.max(minIn, minOut) * 2;
            AudioRecord record = null;
            AudioTrack track = null;
            AcousticEchoCanceler aec = null;
            NoiseSuppressor ns = null;
            AutomaticGainControl agc = null;
            try {
                record = new AudioRecord(source, sampleRate, inChannel, encoding, bufferSize);
                if (record.getState() != AudioRecord.STATE_INITIALIZED) throw new IllegalStateException("AudioRecord init failed");

                int sessionId = record.getAudioSessionId();
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = AcousticEchoCanceler.create(sessionId);
                    if (aec != null) aec.setEnabled(true);
                }
                if (NoiseSuppressor.isAvailable()) {
                    ns = NoiseSuppressor.create(sessionId);
                    if (ns != null) ns.setEnabled(true);
                }
                if (AutomaticGainControl.isAvailable()) {
                    agc = AutomaticGainControl.create(sessionId);
                    if (agc != null) agc.setEnabled(true);
                }

                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder().setUsage(usage).setContentType(contentType).build())
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(sampleRate).setEncoding(encoding).setChannelMask(outChannel).build())
                        .setBufferSizeInBytes(bufferSize)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build();

                record.startRecording();
                track.play();
                byte[] buf = new byte[bufferSize];
                while (running) {
                    int n = record.read(buf, 0, buf.length);
                    if (n > 0) track.write(buf, 0, n, AudioTrack.WRITE_BLOCKING);
                    else if (n < 0) break;
                }
            } catch (Throwable t) {
                Log.e("Mic2BluetoothAEC", "Loopback error", t);
                callback.onError(t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
            } finally {
                try { if (record != null) record.stop(); } catch (Throwable ignored) {}
                if (aec != null) aec.release();
                if (ns != null) ns.release();
                if (agc != null) agc.release();
                if (record != null) record.release();
                try { if (track != null) track.stop(); } catch (Throwable ignored) {}
                if (track != null) track.release();
                cleanupRouting();
                running = false;
            }
        }, "mic-loopback");
        thread.setPriority(Thread.MAX_PRIORITY);
        thread.start();
    }

    public void stop() {
        running = false;
        if (thread != null) {
            try { thread.join(1500); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            thread = null;
        }
    }

    private void cleanupRouting() {
        if (!routedComm) return;
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        try { am.clearCommunicationDevice(); } catch (Throwable ignored) {}
        try { am.setMode(savedAudioMode); } catch (Throwable ignored) {}
        routedComm = false;
    }
}
