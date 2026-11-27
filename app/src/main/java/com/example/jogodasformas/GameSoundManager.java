package com.example.jogodasformas;

import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class GameSoundManager {

    private ToneGenerator toneGen;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService audioExecutor = Executors.newSingleThreadExecutor();
    private volatile boolean isReleased = false;
    private volatile boolean audioTimedOut = false;

    public GameSoundManager() {
        audioExecutor.execute(() -> {
            try {
                toneGen = new ToneGenerator(AudioManager.STREAM_MUSIC, 85);
            } catch (RuntimeException e) {
                toneGen = null;
            }
        });
    }

    private void playToneAsync(final int toneType, final int durationMs) {
        if (isReleased || audioTimedOut) return;

        audioExecutor.execute(() -> {
            if (isReleased || audioTimedOut || toneGen == null) return;
            long start = System.currentTimeMillis();
            try {
                toneGen.startTone(toneType, durationMs);
            } catch (RuntimeException ignored) {
            }
            // Se o driver de áudio travar por mais de 400ms (erro -110), evita novas tentativas
            if (System.currentTimeMillis() - start > 400) {
                audioTimedOut = true;
            }
        });
    }

    public void playPickUp() {
        playToneAsync(ToneGenerator.TONE_PROP_BEEP, 70);
    }

    public void playMatch() {
        playToneAsync(ToneGenerator.TONE_PROP_ACK, 140);
    }

    public void playPop() {
        playToneAsync(ToneGenerator.TONE_PROP_BEEP2, 90);
    }

    public void playLevelComplete() {
        if (isReleased || audioTimedOut) return;

        playToneAsync(ToneGenerator.TONE_DTMF_1, 110);
        handler.postDelayed(() -> playToneAsync(ToneGenerator.TONE_DTMF_4, 110), 120);
        handler.postDelayed(() -> playToneAsync(ToneGenerator.TONE_DTMF_7, 110), 240);
        handler.postDelayed(() -> playToneAsync(ToneGenerator.TONE_PROP_ACK, 320), 360);
    }

    public void release() {
        isReleased = true;
        handler.removeCallbacksAndMessages(null);
        audioExecutor.execute(() -> {
            if (toneGen != null) {
                toneGen.release();
                toneGen = null;
            }
        });
        audioExecutor.shutdown();
    }
}