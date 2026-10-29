
plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.tmatz.hackers_unistroke_keyboard"
    compileSdk = 35
    
    defaultConfig {
        applicationId = "io.github.tmatz.hackers_unistroke_keyboard.nomad"
        minSdk = 16
        targetSdk = 33
        versionCode = 1
        versionName = "1.0-nomad.1"
        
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

    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    // implementation("com.google.android.material:material:1.9.0")
    // implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.appcompat:appcompat:1.6.1")
}
