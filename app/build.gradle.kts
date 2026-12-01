
plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.rcarmo.einkunistroke"
    compileSdk = 35
    
    defaultConfig {
        applicationId = "io.github.rcarmo.einkunistroke"
        // Nomad uses Android 11; API 21 also supports the light/tint configuration.
        minSdk = 21
        targetSdk = 33
        versionCode = 22
        versionName = "1.0-eink.22"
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
        // Debug builds: a stable personal key, when present, so local test builds install over
        // each other. Elsewhere (CI, new checkouts) the standard Android debug key is used.
        val explicitDebugKey = System.getenv("EINK_SIGNING_KEY")
        val personalDebugKey = file(explicitDebugKey
            ?: "${System.getProperty("user.home")}/.local/share/eink-unistroke/signing/debug.keystore")
        if (explicitDebugKey != null || personalDebugKey.exists()) {
            getByName("debug") { storeFile = personalDebugKey }
        }
        // Release builds: signed only when all four variables are set (CI secrets or local).
        val releaseStore = System.getenv("EINK_RELEASE_KEYSTORE")
        if (!releaseStore.isNullOrEmpty()) {
            create("release") {
                storeFile = file(releaseStore)
                storePassword = System.getenv("EINK_RELEASE_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("EINK_RELEASE_KEY_ALIAS")
                keyPassword = System.getenv("EINK_RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // No shrinking: the keyboard is small, and only unshrunk builds have been tested
            // on devices (vendor pen-ink code uses reflection).
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("maven.repo.local", System.getenv("EINK_TEST_MAVEN_CACHE") ?: "${System.getProperty("java.io.tmpdir")}/eink-unistroke/cache/maven")
            it.systemProperty("java.io.tmpdir", System.getenv("TMPDIR") ?: "${System.getProperty("java.io.tmpdir")}/eink-unistroke/tests")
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
