plugins {
    id("com.android.application") version "9.5.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}

buildscript {
    dependencies {
        // مطلوب عشان بلجن Firebase يقدر يقرا app/google-services.json
        classpath("com.google.gms:google-services:4.4.4")
    }
}
