package com.example.jogodasformas;

import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;

public class GameSoundManager {

    private ToneGenerator toneGen;
    private final Handler handler = new Handler(Looper.getMainLooper());

    public GameSoundManager() {
        try {
            toneGen = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
        } catch (RuntimeException e) {
            toneGen = null;
        }
    }

    public void playPickUp() {
        if (toneGen != null) {
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP, 80);
        }
    }

    public void playMatch() {
        if (toneGen != null) {
            toneGen.startTone(ToneGenerator.TONE_PROP_ACK, 150);
        }
    }

    public void playLevelComplete() {
        if (toneGen == null) return;

        toneGen.startTone(ToneGenerator.TONE_DTMF_1, 120);
        handler.postDelayed(() -> {
            if (toneGen != null) toneGen.startTone(ToneGenerator.TONE_DTMF_5, 120);
        }, 140);
        handler.postDelayed(() -> {
            if (toneGen != null) toneGen.startTone(ToneGenerator.TONE_DTMF_9, 250);
        }, 280);
    }

    public void release() {
        if (toneGen != null) {
            toneGen.release();
            toneGen = null;
        }
    }
}
