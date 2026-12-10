plugins {

    alias(libs.plugins.android.application)

    alias(libs.plugins.google.services)
}

android {

    namespace = "com.ridvan.fitx"

    compileSdk {

        version = release(36) {

            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.ridvan.fitx"

        minSdk = 24

        //noinspection OldTargetApi
        targetSdk = 36

        versionCode = 2

        versionName = "1.0.0-alpha"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {

        release {

            optimization {

                enable = false
            }
        }
    }

    compileOptions {

        sourceCompatibility = JavaVersion.VERSION_11

        targetCompatibility = JavaVersion.VERSION_11
    }

    sourceSets {

        getByName("main") {

            assets {

                srcDirs("src/main/assets")
            }
        }
    }
}

dependencies {

    // =====================================
    // MEDIAPIPE
    // =====================================

    implementation(libs.mediapipe.tasks.vision)

    // =====================================
    // ANDROID UI
    // =====================================

    implementation(libs.activity.ktx)

    implementation(libs.appcompat)

    implementation(libs.cardview)

    implementation(libs.constraintlayout)

    implementation(libs.material)

    implementation(libs.androidx.viewpager2)

    // =====================================
    // CAMERAX
    // =====================================

    implementation(libs.camera.core)

    implementation(libs.camera.camera2)

    implementation(libs.camera.lifecycle)

    implementation(libs.camera.view)

    // =====================================
    // FIREBASE
    // =====================================

// =====================================
// FIREBASE
// =====================================


    implementation(platform(libs.firebase.bom))

// Authentication
    implementation(libs.firebase.auth)

// Cloud Firestore
    implementation(libs.firebase.firestore)

// App Check
    implementation(libs.firebase.appcheck.playintegrity)
    // =====================================
    // GOOGLE SIGN-IN
    // =====================================

    implementation("androidx.credentials:credentials:1.3.0")

    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")

    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    //SPLASH SCREEN
    implementation(libs.androidx.core.splashscreen)
    // OPEN SOURCE LICENSES

    implementation("com.google.android.gms:play-services-oss-licenses:17.2.2")

    // =====================================
    // TESTING
    // =====================================

    testImplementation(libs.junit)

    androidTestImplementation(libs.espresso.core)

    androidTestImplementation(libs.ext.junit)
}