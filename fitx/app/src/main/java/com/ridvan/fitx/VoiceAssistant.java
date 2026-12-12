package com.ridvan.fitx;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Log;

import java.util.Locale;
import java.util.Set;
import android.speech.tts.Voice;

public class VoiceAssistant {

    private static final String TAG = "FitXVoice";

    private static final long DUPLICATE_INTERVAL_MS = 400L;

    private static final float COACH_SPEECH_RATE = 0.95f;
    private static final float COACH_PITCH = 0.96f;

    private static final long PENDING_MESSAGE_TIMEOUT_MS = 3000L;
    private final Context context;

    private final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    private TextToSpeech textToSpeech;

    private boolean initialized = false;

    private boolean released = false;

    private long utteranceCount = 0L;

    private String lastMessage = "";

    private long lastSpokenAt = 0L;
    private String pendingMessage = null;

    private int pendingQueueMode = TextToSpeech.QUEUE_FLUSH;

    private long pendingMessageAt = 0L;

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

                        selectPreferredVoice();

                        textToSpeech.setSpeechRate(COACH_SPEECH_RATE);

                        textToSpeech.setPitch(COACH_PITCH);

                        setupSpeechListener();

                        initialized = true;

                        Log.i(TAG, "VOICE_READY");

                        playPendingMessage();
                    })
            );
        });
    }
    // =====================================
// PREFERRED OFFLINE ENGLISH VOICE
// =====================================

    private void selectPreferredVoice() {

        if (textToSpeech == null) {
            return;
        }

        try {

            Set<Voice> voices = textToSpeech.getVoices();

            if (voices == null || voices.isEmpty()) {
                return;
            }

            Voice bestVoice = null;

            for (Voice voice : voices) {

                if (voice == null
                        || voice.getLocale() == null) {

                    continue;
                }

                if (!"en".equalsIgnoreCase(
                        voice.getLocale().getLanguage())) {

                    continue;
                }

                // Prefer the existing US English accent.

                if (!"US".equalsIgnoreCase(
                        voice.getLocale().getCountry())) {

                    continue;
                }

                // Avoid voices requiring internet access.

                if (voice.isNetworkConnectionRequired()) {

                    continue;
                }

                // Avoid voices that still require downloading.

                if (voice.getFeatures() != null
                        && voice.getFeatures().contains(
                        TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) {

                    continue;
                }

                if (bestVoice == null

                        || voice.getQuality()
                        > bestVoice.getQuality()

                        || (voice.getQuality()
                        == bestVoice.getQuality()

                        && voice.getLatency()
                        < bestVoice.getLatency())) {

                    bestVoice = voice;
                }
            }

            if (bestVoice != null) {

                int result =
                        textToSpeech.setVoice(bestVoice);

                if (result == TextToSpeech.SUCCESS) {

                    Log.i(
                            TAG,
                            "SELECTED_VOICE: "
                                    + bestVoice.getName()
                                    + " | Quality: "
                                    + bestVoice.getQuality()
                    );
                }

            } else {

                Log.i(
                        TAG,
                        "Using default English voice"
                );
            }

        } catch (RuntimeException exception) {

            Log.w(
                    TAG,
                    "Preferred voice selection failed",
                    exception
            );
        }
    }

// =====================================
// PLAY PENDING INSTRUCTION
// =====================================

    private void playPendingMessage() {

        if (pendingMessage == null) {
            return;
        }

        String message = pendingMessage;

        int queueMode = pendingQueueMode;

        long age =
                SystemClock.elapsedRealtime()
                        - pendingMessageAt;

        pendingMessage = null;

        pendingMessageAt = 0L;

        if (age <= PENDING_MESSAGE_TIMEOUT_MS) {

            speakInternal(message, queueMode);
        }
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

        if (released || message == null) {

            return;
        }

        String cleanMessage = message.trim();

        if (cleanMessage.isEmpty()) {

            return;
        }

        if (!initialized || textToSpeech == null) {

            pendingMessage = cleanMessage;

            pendingQueueMode = queueMode;

            pendingMessageAt =
                    SystemClock.elapsedRealtime();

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

            pendingMessage = null;

            pendingMessageAt = 0L;

            pendingQueueMode = TextToSpeech.QUEUE_FLUSH;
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

            pendingMessage = null;

            pendingMessageAt = 0L;

            pendingQueueMode = TextToSpeech.QUEUE_FLUSH;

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