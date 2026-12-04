# Validation

The local build entry point executes `testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest`. Compiling the device test APK does not execute its tests. Actual execution results for the supplied snapshot are recorded separately in `BUILD_REPORT.md`.

## Automated host tests

Seventeen JUnit tests exercise blank/long titles, invalid starts, invalid and overflow durations, 24:00 end boundaries, overlap and adjacency semantics, cross-date isolation, Persian/Arabic/ASCII numeric parsing, invalid clock values, lock enforcement, queued writes after relocking, ruler coordinates, proportional heights, slot snapping, all-minute hit-test round trips, current/next selection and new-task duration limits.

## Native device integration tests

The test APK contains a platform-only `Instrumentation` runner, with no third-party runtime. Its five integration tests cover:

- Actual SQLite create/update/delete, different-date isolation, close/reopen persistence, and optional-value persistence.
- Actual repository rejection of create, update and delete while locked.
- Overlap rejection, adjacent insertion, SQL trigger enforcement and preservation of existing tasks.
- Native card positioning, exact duration ratios, complete absence of empty chip Views, bundled text typefaces, RTL layout, and current-time accessible label updates.
- Actual Activity launch in locked mode, disabled empty slots, deliberate unlock, and native editor opening after an accessible slot activation. This test leaves no saved task behind.

With an authorized device or booted emulator connected, run from Windows CMD in the project folder:

```bat
gradlew.bat assembleDebug assembleDebugAndroidTest
"%ANDROID_HOME%\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
"%ANDROID_HOME%\platform-tools\adb.exe" install -r app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
"%ANDROID_HOME%\platform-tools\adb.exe" shell am instrument -w ir.daylight.timeline.test/ir.daylight.timeline.PlannerTestRunner
```

Expected final output: `5 tests, 0 failures`. Each failure includes a stack trace and a failed instrumentation status. Test database names are unique and removed after each test. User schedules are not touched.

## Device acceptance checklist

Test on API 26 and a current API 36 phone/emulator, narrow and wide displays, Persian and English system locales, TalkBack, and large system font sizes.

1. Cold-launch: black background and light system icons, centered Persian heading/date, lock physically top right; timeline initially near the current time. An empty day contains no fabricated tasks.
2. While locked, tap/long-press/drag cards and empty slots. Read-only details may open; no editor or delete/move/resize path is available. There are no drag/resize handlers.
3. Unlock, tap an empty slot and confirm the start is prefilled. Save a task with optional fields blank: only title and time/duration appear. Add location/items separately and confirm only nonblank chips exist.
4. Save tasks at 00:00, 12:26 and 23:59 (last duration one minute). Compare start position and duration ratios. Short cards remain readable through a uniformly expanded day scale. Larger text wraps without clipped content.
5. Submit blank title, 24:00 start, malformed time, zero/negative duration, a cross-midnight range and an overlap. Every invalid input stays in the dialog and shows a specific error. An adjacent task succeeds.
6. Edit start and duration. Delete, cancel the confirmation, then delete and confirm. Relock and repeat attempted modifications.
7. Force-stop and reopen: stored tasks remain, editing starts locked. Navigate forward/back across month/year boundaries. Dates and tasks match the selected day.
8. Scroll manually; wait through minute boundaries. The green marker/label moves with no automatic scroll. Change time zone or clock and resume. Marker exists only for today. At midnight the followed current day advances while preserving the time anchor.
9. Rotate while scrolled, and while editing. Selected date and visible time anchor restore, editing relocks, and the draft resumes after deliberate unlock. Background/foreground also relocks.
10. Use TalkBack to unlock, navigate days, focus a card, and activate an empty slot; use the dialog to set an exact minute. Inspect every dialog/control for Vazirmatn and correct RTL. System IME text is controlled by the installed keyboard.
11. Enable airplane mode, restart and exercise CRUD. No permission prompt, account flow, alarm, notification or network feature appears.

Device-only visual, IME, TalkBack and lifecycle checks must be reported as unexecuted if no device/emulator is available. Passing host tests or lint does not establish those outcomes.
