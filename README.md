
# روزِ من · ADHD Daily Timeline

A small Persian-first, native Android daily planner. One black screen contains the selected day, a protected/edit toggle, a 24-hour ruler and task cards. The app works entirely offline and requests **zero Android permissions**.

## Use

- The app starts locked. Tap the lock at the **top right** to deliberately enable editing. It relocks when the Activity leaves the foreground, including rotation. Existing tasks can be read while locked.
- Use the two arrows to change days. Tap the day heading to return to today. Dates use the Persian calendar; database dates use ISO Gregorian dates for stable storage.
- While unlocked, tap empty time to add a task. The tap selects the preceding 15-minute slot; the dialog accepts any exact minute. Enter start time in 24-hour `HH:mm` form and duration in minutes. ASCII, Persian and Arabic-Indic digits are understood.
- Tap a task while unlocked to change its title, start, duration, optional location or items. Delete requires a second confirmation. Overlaps are rejected; adjacent tasks are allowed. Tasks must end by 24:00 on their selected day. Durations can be 1–1440 minutes as long as they fit.
- Empty optional values create **no chip Views**. Task details remain available by tapping a card in locked mode. Long text wraps. A uniform day scale grows if needed to fit very short tasks or large fonts while preserving exact duration ratios.
- The green line marks the current local minute on **today only**. It updates at minute boundaries and on clock/time-zone changes. Opening another day initially positions it near the same clock time. Clock updates do not scroll the view. A muted status line identifies the current or next task; its card has a subdued green border.
- TalkBack can focus cards and, when unlocked, half-hour empty slots. An accessible slot activation preselects its start; the editor permits finer times. All controls have at least 48 dp targets and all app-created text uses the bundled Vazirmatn font. The platform keyboard is supplied by the user's input method.

## Toolchain

| Component | Version |
|---|---|
| Android Gradle Plugin | 9.5.3 stable |
| Gradle Wrapper | 9.6.0, distribution SHA-256 pinned |
| Kotlin | 2.2.10, supplied by AGP's built-in Kotlin support |
| JDK | 17 recommended; JVM bytecode target 17 |
| compileSdk / targetSdk | 36 / 36 |
| SDK Build Tools | 36.0.0 |
| minSdk | 26 (Android 8.0) |

Official compatibility references and SDK selection rationale are in [docs/TOOLCHAIN.md](docs/TOOLCHAIN.md). All app code is Kotlin and uses framework Views, `Activity`, `ScrollView` and `SQLiteOpenHelper`. The only automatically supplied runtime library is Kotlin stdlib. JUnit 4.13.2 is used only for host unit tests. Build-time downloads require internet on the build machine; the installed app has no networking capability.

## Local setup on Windows CMD

Install Python 3.10 or newer, a stable Temurin **JDK 17**, and Android Studio or the Android SDK command-line tools. Open a new CMD window. Replace the two example installation directories with your actual locations:

```bat
set "JAVA_HOME=C:\Tools\jdk-17"
set "ANDROID_HOME=C:\Android\Sdk"
set "PATH=%JAVA_HOME%\bin;%ANDROID_HOME%\platform-tools;%PATH%"
"%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat" --licenses
"%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat" "platforms;android-36" "build-tools;36.0.0" "platform-tools"
cd /d "ADHD_Daily_Timeline"
python tools\project_tool.py preflight
build_debug.bat
```

Run `cd /d` with the full path to the extracted project when it is not under the current directory. `build_debug.bat` works from other directories too: it finds its own project directory. It uses Python on PATH, falling back to the Windows `py -3` launcher. No globally installed Gradle is required.

The build script runs **unit tests, lint, assembleDebug and assembleDebugAndroidTest**, preserves Gradle's exit status, writes the complete log to `verification-output/gradle-build.log`, and verifies the APK signature, embedded fonts and permission-free compiled manifest. APK:

```text
app\build\outputs\apk\debug\app-debug.apk
```

You can also run the wrapper directly:

```bat
gradlew.bat --no-daemon --console=plain --stacktrace testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
```

For Linux/macOS, export `JAVA_HOME` and `ANDROID_HOME`, install the same SDK components, then run:

```sh
chmod +x gradlew build_debug.sh
./build_debug.sh
```

To import in Android Studio, open the **project folder containing `settings.gradle.kts`**, choose a compatible stable Android Studio release with AGP 9.5 support, select JDK 17 as the Gradle JDK, and allow Gradle sync. Studio can write a private `local.properties`; it is excluded from exports.

## Install the debug APK

Connect an Android 8.0+ device with USB debugging enabled and authorize the computer:

```bat
"%ANDROID_HOME%\platform-tools\adb.exe" devices
"%ANDROID_HOME%\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
"%ANDROID_HOME%\platform-tools\adb.exe" shell am start -n ir.daylight.timeline/.MainActivity
```

Alternatively, copy the APK to the phone and open it using the phone's file manager. Android may ask to permit installation from that file manager. Debug APKs use a machine-generated Android debug certificate and are suitable for testing. Rebuilding on a different machine can produce a different certificate; Android will refuse an update signed by another certificate. Preserve the original debug keystore or uninstall the old app first, understanding that uninstalling deletes its local tasks.

## GitHub Actions APK

1. Create a GitHub repository and put **the contents of this project folder at its root**, including `.github/workflows/android-apk.yml` and the wrapper JAR. No signing secrets are needed.
2. Push a commit, open a pull request, or open **Actions → Android debug APK → Run workflow**.
3. The workflow runs on `ubuntu-24.04`, installs Temurin 17, accepts SDK licenses, explicitly installs API 36 and Build Tools 36.0.0, configures caching with the official Gradle setup action, then runs the same validation and build tasks.
4. Open the completed successful run. Under **Artifacts**, download **ADHD-Daily-Timeline-debug**. Extract its ZIP to obtain `app-debug.apk`, then install it as above. The artifact is retained for 14 days.
5. If a run fails, open the first failed step and inspect its actual error. Validation reports are also uploaded as **Android-validation-reports** when available. Fix the cause, commit the fix and rerun the workflow. A repository or authenticated GitHub connection is needed to execute hosted CI; merely supplying a workflow does not constitute a CI run.

## Verification and source export

```bat
python tools\project_tool.py preflight --source-only
python tools\project_tool.py verify-apk
```

The first command performs structural checks without requiring a JDK or SDK; it **does not compile Kotlin**. JVM tests and lint reports are under `app/build/reports/`. Optional platform integration tests use a small native instrumentation runner; see [docs/QA.md](docs/QA.md) for commands and a device checklist. See [BUILD_REPORT.md](BUILD_REPORT.md) for the delivered snapshot's actual results.

To create a source ZIP, run from the directory **containing** `ADHD_Daily_Timeline`:

```bat
python ADHD_Daily_Timeline\tools\project_tool.py package
python ADHD_Daily_Timeline\tools\project_tool.py verify-zip ADHD_Daily_Timeline_Source.zip
```

The standard-library utility detects the process current directory with `Path.cwd()`, exports there and runs `ZipFile.testzip()`. It refuses to replace an existing ZIP unless you explicitly pass `--replace`. It excludes build outputs, caches, IDE files, `local.properties`, APKs, temporary files and keys. The ZIP has one `ADHD_Daily_Timeline/` top-level folder and preserves Unix executable bits. Source export requires no third-party Python packages.

## Troubleshooting

- **No Java / wrong Java:** set `JAVA_HOME` to the JDK root, with `bin/java` and `bin/javac`, and reopen CMD after changing permanent variables. JDK 17 is the reference toolchain.
- **SDK location not found:** set `ANDROID_HOME` or configure SDK location in Android Studio. If both SDK environment variables are defined, point them at the same directory.
- **Missing platform / build tools:** install exactly `platforms;android-36` and `build-tools;36.0.0` with `sdkmanager`; run `sdkmanager --licenses` interactively if licenses are not accepted. The preflight names missing components.
- **Dependency or wrapper download failed:** the build machine needs HTTPS access to `services.gradle.org`, GitHub's distribution hosting, Google Maven and Maven Central. Check the logged error and your proxy/certificate configuration. The installed app still runs offline.
- **Font/wrapper integrity failed:** bundled assets are hashed in `licenses/upstream-assets.json`. Inspect changed files before restoring them. `python tools/fetch_assets.py` fetches only pinned, original upstream font/wrapper assets and refuses to replace modified content.
- **Tasks failed to load:** the status line becomes a retry control; tap it to retry. A failed save keeps the editor's entered text. No automatic destructive database reset is performed.
- **Editor interrupted:** leaving the foreground locks editing and retains an in-memory draft; deliberately unlock to continue it. Saved Activity state preserves the draft on recreation. Navigating to another day discards an unsubmitted draft. Persisted tasks remain in SQLite across app restarts.

Data lives only in the app-private `daily_timeline.db`. There are no accounts, alarms, reminders, notifications, analytics, background services or cloud sync. Android backup and device transfer are excluded. Deleting/uninstalling the app removes its data.

## References and attribution

The supplied screenshot informed the single-day structure. Daytile's public README and GPL-3.0-or-later license were reviewed as behavioral references; this application's source and assets were written/selected independently. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). Vazirmatn v33.003 is bundled unmodified under the original SIL Open Font License 1.1 in `licenses/Vazirmatn-OFL.txt`.
=======
# saver
 331bdb8f9ef7817613ffcf4ecdfb1a829b7eee6a
