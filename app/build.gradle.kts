plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.example.braindump"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.braindump"

        minSdk = 26

        targetSdk = 37

        versionCode = 3
        versionName = "2.1.0"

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

    buildFeatures {
        compose = true
    }
}

dependencies {

    // =========================================================
    // ROOM 3
    // =========================================================

    val room_version = "3.0.0"

    implementation(
        "androidx.room3:room3-runtime:$room_version"
    )
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.16.1")

    ksp(
        "androidx.room3:room3-compiler:$room_version"
    )


    // =========================================================
    // SQLITE DRIVER FOR ROOM 3
    // =========================================================

    implementation(
        "androidx.sqlite:sqlite-framework:2.7.0"
    )


    // =========================================================
    // COMPOSE
    // =========================================================

    implementation(
        platform(libs.androidx.compose.bom)
    )

    implementation(
        libs.androidx.activity.compose
    )

    implementation(
        libs.androidx.compose.material3
    )

    implementation(
        libs.androidx.compose.ui
    )

    implementation(
        libs.androidx.compose.ui.graphics
    )

    implementation(
        libs.androidx.compose.ui.tooling.preview
    )

    implementation(
        libs.androidx.core.ktx
    )

    implementation(
        libs.androidx.lifecycle.runtime.ktx
    )


    // =========================================================
    // TESTING
    // =========================================================

    testImplementation(
        libs.junit
    )

    androidTestImplementation(
        platform(libs.androidx.compose.bom)
    )

    androidTestImplementation(
        libs.androidx.compose.ui.test.junit4
    )

    androidTestImplementation(
        libs.androidx.espresso.core
    )

    androidTestImplementation(
        libs.androidx.junit
    )

    debugImplementation(
        libs.androidx.compose.ui.test.manifest
    )

    debugImplementation(
        libs.androidx.compose.ui.tooling
    )
}
