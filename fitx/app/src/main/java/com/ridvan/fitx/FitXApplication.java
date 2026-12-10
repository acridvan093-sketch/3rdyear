package com.ridvan.fitx;

import android.app.Application;

import com.google.firebase.FirebaseApp;
import com.google.firebase.appcheck.FirebaseAppCheck;
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory;

public class FitXApplication extends Application {

    @Override
    public void onCreate() {

        super.onCreate();

        // =====================================
        // INITIALIZE FIREBASE
        // =====================================

        FirebaseApp.initializeApp(this);

        // =====================================
        // INITIALIZE FIREBASE APP CHECK
        // =====================================

        FirebaseAppCheck firebaseAppCheck =
                FirebaseAppCheck.getInstance();

        firebaseAppCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
        );
    }
}