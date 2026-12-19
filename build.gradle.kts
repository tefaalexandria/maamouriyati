plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
}

buildscript {
    dependencies {
        // نسخة Kotlin اللي بيستخدمها الدعم المدمج في AGP 9 (GeckoView 162 متبني بـ2.4)
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
        // مطلوب عشان بلجن Firebase يقدر يقرا app/google-services.json
        classpath("com.google.gms:google-services:4.4.4")
    }
}
