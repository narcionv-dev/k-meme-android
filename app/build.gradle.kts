plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 실행마다 versionCode가 올라가도록 CI 실행 번호를 쓴다. 로컬 빌드(환경변수 없음)는 1.
val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.takeIf { it > 0 } ?: 1
val ciRunAttempt = System.getenv("GITHUB_RUN_ATTEMPT")?.toIntOrNull()?.takeIf { it > 0 } ?: 1

// 고정 서명 키: Gradle 프로퍼티(-PkkabiSigning...) 또는 환경변수에서 읽는다.
// 값이 없으면 비워 두고, 아래에서 기존처럼 debug 서명(러너가 새로 만드는 키)으로 빌드한다.
fun signingValue(propertyName: String, envName: String): String? =
    (providers.gradleProperty(propertyName).orNull ?: System.getenv(envName))
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

val fixedSigningStorePath = signingValue("kkabiSigningStoreFile", "ANDROID_KEYSTORE_PATH")
val fixedSigningStorePassword = signingValue("kkabiSigningStorePassword", "ANDROID_KEYSTORE_PASSWORD")
val fixedSigningKeyAlias = signingValue("kkabiSigningKeyAlias", "ANDROID_KEY_ALIAS")
val fixedSigningKeyPassword = signingValue("kkabiSigningKeyPassword", "ANDROID_KEY_PASSWORD")
val useFixedSigning = fixedSigningStorePath != null &&
    File(fixedSigningStorePath).isFile &&
    fixedSigningStorePassword != null &&
    fixedSigningKeyAlias != null

android {
    namespace = "com.kkabi.kmeme"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kkabi.kmeme"
        minSdk = 26
        targetSdk = 35
        // 같은 키로 서명하면 versionCode만 크면 기존 앱 위에 덮어 설치된다.
        versionCode = ciRunNumber
        versionName = "1.0.$ciRunNumber" + if (ciRunAttempt > 1) ".$ciRunAttempt" else ""
    }

    signingConfigs {
        if (useFixedSigning) {
            create("kkabi") {
                storeFile = File(fixedSigningStorePath!!)
                storePassword = fixedSigningStorePassword
                keyAlias = fixedSigningKeyAlias
                keyPassword = fixedSigningKeyPassword ?: fixedSigningStorePassword
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    buildTypes {
        debug {
            // 고정 키가 준비돼 있으면 debug 빌드도 그 키로 서명한다.
            if (useFixedSigning) {
                signingConfig = signingConfigs.getByName("kkabi")
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (useFixedSigning) {
                signingConfig = signingConfigs.getByName("kkabi")
            }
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
    // Compose (BOM으로 ui/material3/foundation 버전을 한 번에 맞춘다)
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    // Compose가 끌어오는 버전(1.7.3)을 최신 안정판으로 고정한다(만화 뷰어 프로젝트와 같은 선택).
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
}
