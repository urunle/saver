# Toolchain decisions

Compatibility documentation checked during implementation:

- [AGP 9.5 release notes](https://developer.android.com/build/releases/agp-9-5-0-release-notes): stable 9.5.3, Gradle minimum/default 9.6.0, JDK minimum/default 17, Build Tools minimum/default 36.0.0, supports up to API 37.
- [Official published AGP 9.5.3 POM](https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/9.5.3/gradle-9.5.3.pom): verifies the stable artifact exists and supplies Kotlin Gradle plugin 2.2.10.
- [Built-in Kotlin documentation](https://developer.android.com/build/migrate-to-built-in-kotlin): AGP 9.0–9.5 provides KGP 2.2.10. Apply only `com.android.application`; applying the old `org.jetbrains.kotlin.android` plugin as well would conflict. The compiler JVM target follows `compileOptions`, set to Java 17.
- [Gradle 9.6.0 compatibility matrix](https://docs.gradle.org/9.6.0/userguide/compatibility.html): JDK 17 is supported. Gradle's own embedded Kotlin 2.3.21 implements the Kotlin DSL; the app compiler remains AGP's 2.2.10.
- [Official Gradle distribution checksum](https://services.gradle.org/distributions/gradle-9.6.0-bin.zip.sha256) is pinned in `gradle-wrapper.properties`.
- [Stable Android SDK repository feed](https://dl.google.com/android/repository/repository2-1.xml): numeric stable API 36 platform is available. The [Android 17 SDK page](https://developer.android.com/about/versions/17/setup-sdk) still describes the platform as **Cinnamon Bun Preview**. API 36 was selected as the latest appropriate verified non-preview platform; no preview SDK or extension SDK is required. Build Tools 36.0.0 follows AGP's default; the CI installs this exact version.

The wrapper scripts and JAR are unmodified files from Gradle's `v9.6.0` tag. Their provenance and SHA-256 values are recorded in `licenses/upstream-assets.json`. Gradle itself is downloaded and checksum-verified on the first build. A global Gradle installation is neither required nor used.

The minimum API is 26, permitting `java.time`, bundled font resources and current native accessibility APIs without compatibility libraries. Framework native Views avoid a UI runtime dependency. Java source is not used.

GitHub Actions uses stable release tags: `actions/checkout@v6`, `actions/setup-java@v6`, `gradle/actions/setup-gradle@v6.4.1`, and `actions/upload-artifact@v7`. There are no actions pinned to `main`, preview build tools, release candidates or developer snapshots. Hosted workflow execution results are distinct from local build results.
