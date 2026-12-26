plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.saayu.collection"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.saayu.collection"
        minSdk = 33
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
        buildConfigField("boolean", "DEMO", "false")
    }

    buildTypes {
        // A separate app (id ending in .demo) with sample sarees, customers and orders, for trying the flows.
        create("demo") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            buildConfigField("boolean", "DEMO", "true")
            matchingFallbacks += listOf("debug")
        }
        // The APK for Saayu's phone: same id and key as the debug app (so it installs over it), with only the
        // 64-bit ARM libraries. Not debuggable: a debuggable app scrolls badly, but it also means adb "run-as"
        // cannot read its files. The other builds and any Play Store bundle keep every processor type.
        create("phone") {
            initWith(getByName("debug"))
            isDebuggable = false
            ndk { abiFilters += "arm64-v8a" }
            matchingFallbacks += listOf("debug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    // The release lint check of non-debuggable builds needs downloads, and builds here run offline.
    lint { checkReleaseBuilds = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    packaging {
        resources.excludes += "META-INF/versions/9/OSGI-INF/MANIFEST.MF"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Room writes each schema version here, so migrations can be tested against the real old tables.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // Builds the laptop view's certificates; Android has no way to do that itself.
    implementation(libs.bouncycastle.pkix)
    // Password-protected backups: streaming authenticated encryption.
    implementation(libs.tink.android)
    // The laptop sign-in QR scanner; it runs in Google Play services and needs no camera permission.
    implementation(libs.play.services.code.scanner)
    // Reading courier labels (Shipping Inbox): bundled models, works offline.
    implementation(libs.mlkit.barcode)
    implementation(libs.mlkit.text)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons.extended)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.work)
    debugImplementation(libs.androidx.compose.ui.tooling)
    "phoneImplementation"(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
    // Layout tests on the JVM. The test registers its own activity, so no app build gets one.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
}
