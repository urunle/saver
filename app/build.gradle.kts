plugins {
    id("com.android.application")
}

android {
    namespace = "ir.daylight.timeline"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "ir.daylight.timeline"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "ir.daylight.timeline.PlannerTestRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkAllWarnings = true
    }
}

dependencies {
    // Only Kotlin stdlib is added by AGP at runtime. JUnit is JVM test-only.
    testImplementation("junit:junit:4.13.2")
}
