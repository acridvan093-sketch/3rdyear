package com.ridvan.fitx;

import android.content.Context;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

public class VoiceAssistant {

    private TextToSpeech textToSpeech;
    private Context context;

    public VoiceAssistant(Context context) {
        this.context = context;
    }

    public void initialize() {

        textToSpeech = new TextToSpeech(context, status -> {

            if (status == TextToSpeech.SUCCESS) {
                textToSpeech.setLanguage(Locale.US);

            }

        });

    }


    public void speak(String message) {

        textToSpeech.speak(
                message,
                TextToSpeech.QUEUE_FLUSH,
                null,
                null
        );

    }

}