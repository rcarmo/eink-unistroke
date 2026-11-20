
plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.tmatz.hackers_unistroke_keyboard"
    compileSdk = 35
    
    defaultConfig {
        applicationId = "io.github.tmatz.hackers_unistroke_keyboard.nomad"
        // Nomad uses Android 11; API 21 also supports the light/tint configuration.
        minSdk = 21
        targetSdk = 33
        versionCode = 13
        versionName = "1.0-nomad.13"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        
        vectorDrawables { 
            useSupportLibrary = true
        }
    }
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file(System.getenv("NOMAD_SIGNING_KEY") ?: "${System.getProperty("user.home")}/.local/share/nomad-unistroke/signing/debug.keystore")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("maven.repo.local", System.getenv("NOMAD_TEST_MAVEN_CACHE") ?: "${System.getProperty("java.io.tmpdir")}/nomad-unistroke/cache/maven")
            it.systemProperty("java.io.tmpdir", System.getenv("TMPDIR") ?: "${System.getProperty("java.io.tmpdir")}/nomad-unistroke/tests")
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    // implementation("com.google.android.material:material:1.9.0")
    // implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.appcompat:appcompat:1.6.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation("androidx.test:core:1.5.0")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.2.0")
}
