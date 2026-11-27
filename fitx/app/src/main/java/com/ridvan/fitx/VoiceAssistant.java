package com.ridvan.fitx;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.util.Locale;

public class VoiceAssistant {

    private static final String TAG = "FitXVoice";

    private static final long DUPLICATE_INTERVAL_MS = 400L;

    private final Context context;

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private TextToSpeech textToSpeech;

    private boolean initialized = false;

    private boolean released = false;

    private long utteranceCount = 0L;

    private String lastMessage = "";

    private long lastSpokenAt = 0L;

    // =====================================
    // CONSTRUCTOR
    // =====================================

    public VoiceAssistant(Context context) {

        this.context = context.getApplicationContext();
    }

    // =====================================
    // INITIALIZATION
    // =====================================

    public void initialize() {

        runOnMainThread(() -> {

            if (textToSpeech != null || released) {
                return;
            }

            textToSpeech = new TextToSpeech(

                    context,

                    status -> mainHandler.post(() -> {

                        if (released || textToSpeech == null) {
                            return;
                        }

                        if (status != TextToSpeech.SUCCESS) {

                            Log.e(TAG, "Voice initialization failed");

                            return;
                        }

                        int languageResult =
                                textToSpeech.setLanguage(Locale.US);

                        if (languageResult ==
                                TextToSpeech.LANG_MISSING_DATA ||

                                languageResult ==
                                        TextToSpeech.LANG_NOT_SUPPORTED) {

                            Log.e(TAG, "English voice unavailable");

                            return;
                        }

                        textToSpeech.setSpeechRate(1.0f);

                        textToSpeech.setPitch(1.0f);

                        setupSpeechListener();

                        initialized = true;

                        Log.i(TAG, "VOICE_READY");
                    })
            );
        });
    }

    // =====================================
    // SPEECH LISTENER
    // =====================================

    private void setupSpeechListener() {

        if (textToSpeech == null) {
            return;
        }

        textToSpeech.setOnUtteranceProgressListener(

                new UtteranceProgressListener() {

                    @Override
                    public void onStart(String utteranceId) {

                        Log.d(TAG, "Speech started: " + utteranceId);
                    }

                    @Override
                    public void onDone(String utteranceId) {

                        Log.d(TAG, "Speech completed: " + utteranceId);
                    }

                    @Override
                    public void onError(String utteranceId) {

                        Log.w(TAG, "Speech failed: " + utteranceId);
                    }
                }
        );
    }

    // =====================================
    // IMMEDIATE SPEECH
    //
    // Used for:
    // Begin
    // Repetition counting
    // Posture correction
    // Keep going
    // =====================================

    public void speak(String message) {

        runOnMainThread(() ->

                speakInternal(
                        message,
                        TextToSpeech.QUEUE_FLUSH
                )
        );
    }

    // =====================================
    // QUEUED SPEECH
    //
    // Used for:
    // Rest announcements
    // Workout completion
    //
    // Allows the final repetition announcement
    // to finish before the next message.
    // =====================================

    public void speakAfterCurrent(String message) {

        runOnMainThread(() ->

                speakInternal(
                        message,
                        TextToSpeech.QUEUE_ADD
                )
        );
    }

    // =====================================
    // INTERNAL SPEECH PROCESSING
    // =====================================

    private void speakInternal(
            String message,
            int queueMode) {

        if (released ||
                !initialized ||
                textToSpeech == null ||
                message == null) {

            return;
        }

        String cleanMessage = message.trim();

        if (cleanMessage.isEmpty()) {
            return;
        }

        long now = SystemClock.elapsedRealtime();

        // Prevent accidental immediate duplication.
        // Repeated counts in later sets remain allowed.

        boolean duplicate =

                cleanMessage.equalsIgnoreCase(lastMessage) &&

                        now - lastSpokenAt < DUPLICATE_INTERVAL_MS;

        if (duplicate) {

            Log.d(TAG, "Duplicate speech ignored");

            return;
        }

        String utteranceId =
                "fitx_voice_" + (++utteranceCount);

        int result = textToSpeech.speak(

                cleanMessage,

                queueMode,

                null,

                utteranceId
        );

        if (result == TextToSpeech.SUCCESS) {

            lastMessage = cleanMessage;

            lastSpokenAt = now;

        } else {

            Log.w(TAG, "Unable to speak: " + cleanMessage);
        }
    }

    // =====================================
    // STOP SPEECH
    //
    // Called when the activity is paused.
    // =====================================

    public void stop() {

        runOnMainThread(() -> {

            if (textToSpeech != null) {

                textToSpeech.stop();
            }

            lastMessage = "";

            lastSpokenAt = 0L;
        });
    }

    // =====================================
    // RELEASE VOICE RESOURCES
    //
    // Called when the activity is destroyed.
    // =====================================

    public void shutdown() {

        runOnMainThread(() -> {

            if (released) {
                return;
            }

            released = true;

            initialized = false;

            if (textToSpeech != null) {

                textToSpeech.stop();

                textToSpeech.shutdown();

                textToSpeech = null;
            }

            lastMessage = "";

            lastSpokenAt = 0L;

            mainHandler.removeCallbacksAndMessages(null);

            Log.i(TAG, "VOICE_RELEASED");
        });
    }

    // =====================================
    // MAIN THREAD SAFETY
    // =====================================

    private void runOnMainThread(Runnable action) {

        if (Looper.myLooper() == Looper.getMainLooper()) {

            action.run();

        } else {

            mainHandler.post(action);
        }
    }
}