import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// نسخة المتجر (هواوي AppGallery): المحدّث الذاتي مقفول تمامًا في البناء ده.
// تُبنى بـ -Pstore، وبناء جيت هاب العادي بيفضل زي ما هو.
val storeBuild: Boolean = project.findProperty("store") != null

// المعماريات اللي بتتحط في الـAPK (افتراضي: arm64 بس)
val abis: List<String> = (project.findProperty("abi") as String?)
    ?.split(",")
    ?.map { it.trim() }
    ?.filter { it.isNotEmpty() }
    ?: listOf("arm64-v8a")

android {
    namespace = "com.maamouriyati.app"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "com.maamouriyati.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 43
        versionName = "1.3.8"
        buildConfigField("boolean", "STORE_BUILD", storeBuild.toString())
        resourceConfigurations += listOf("ar", "en")
        // الإصدار المنشور arm64 بس. للاختبار على محاكي x86_64: -Pabi=x86_64
        ndk { abiFilters += abis }
    }

    signingConfigs {
        create("release") {
            val props = Properties()
            val f = rootProject.file("keystore.properties")
            if (f.exists()) {
                props.load(f.inputStream())
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            // بناء من غير توقيع (للاختبار على السيرفر): -Punsigned
            if (project.findProperty("unsigned") == null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "1400m"
            it.systemProperty("robolectric.logging", "stdout")
        }
    }

    packaging {
        jniLibs { useLegacyPackaging = true }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("org.mozilla.geckoview:geckoview-omni:162.0.20261214154921")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
    implementation("com.google.firebase:firebase-analytics")
    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit-ktx:1.2.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// بلجن Firebase بيتفعّل بس لما ملف الإعدادات يكون موجود في app/.
// كده البناء بيفضل شغال قبل ما google-services.json يوصل.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}
