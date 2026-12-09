plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.remy.kelaseman"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.remy.kelaseman"
        minSdk = 26
        targetSdk = 34
        versionCode = 13
        versionName = "1.2.2"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // WebRTC نیتیو — org.webrtc:google-webrtc روی Maven Central نیست؛
    // آینه‌ی Infobip همان API بالادستی را دارد (POM و AAR روی repo1).
    // ⚠️ نسخه‌های جدید Infobip خراب‌اند: 1.0.45036 کلاس org.webrtc.Environment را
    // نداشت و 1.0.48228 / 48228t / 48246t کلاسِ تولیدشده‌ی
    // org.webrtc.PeerConnectionFactoryJni را ندارند؛ هر دو با NoClassDefFoundError
    // در PeerConnectionFactory.initialize() کرش می‌کنند (ثابت‌شده روی گوشی، گزارش
    // ۲۰۲۶-۱۲-۰۹: Failed resolution of: Lorg/webrtc/PeerConnectionFactoryJni).
    // 1.0.39061 (M118) سبک قدیمیِ native مستقیم را دارد و کامل است: classes.jar آن
    // نه به PeerConnectionFactoryJni ارجاع می‌دهد نه به Environment، و .so آن
    // ۲۱ نماد Java_org_webrtc_PeerConnectionFactory_native* را صادر می‌کند —
    // همه‌ی API استفاده‌شده در RtcClient (initialize/builder/ADM/Camera2/…) چک شد.
    // عوضش نکن مگر کامل بودن نسخه‌ی جدید با همین چک‌ها ثابت شود.
    implementation("com.infobip:google-webrtc:1.0.39061")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
