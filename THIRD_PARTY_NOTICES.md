# Third-party notices and provenance

## Vazirmatn

Vazirmatn v33.003 Regular and Medium TTFs are bundled **unmodified** in `app/src/main/res/font/`. Copyright 2022 The Vazirmatn Project Authors, with the font's full original notice and SIL Open Font License 1.1 in [licenses/Vazirmatn-OFL.txt](licenses/Vazirmatn-OFL.txt).

Official source: <https://github.com/rastikerdar/vazirmatn/tree/v33.003>. Vazirmatn is by Saber Rastikerdar and contributors. Its upstream license retains all original authorship and font notices, including the Latin glyph source notices. The font works without network access. Renaming Android resource filenames does not modify the font files or their internal names.

## Gradle and Kotlin

The Gradle wrapper scripts and wrapper JAR come unmodified from <https://github.com/gradle/gradle/tree/v9.6.0>, under Apache License 2.0, included as `licenses/Gradle-Apache-2.0.txt`. The downloadable Gradle distribution has its own notices. Kotlin standard library is Apache 2.0; its license is included as `licenses/Kotlin-Apache-2.0.txt`. Build tools and the test-only JUnit library retain their respective upstream licenses.

Pinned asset URLs, byte sizes and SHA-256 hashes are in `licenses/upstream-assets.json`. `tools/fetch_assets.py` can retrieve these exact assets using only Python's standard library.

## Daytile review

Behavioral reference: <https://github.com/Adiseny/daytile>, README and `LICENSE.md`, reviewed during implementation. Its README describes tapping a 24-hour timeline to create time blocks, moving/resizing, date navigation and offline database storage. Its license is **GPL-3.0-or-later**, copyright 2026 Adiseny, and covers its original code, docs and assets. Its license requires corresponding source and GPL compliance for distributed derivative versions.

This project's application code, resources and documentation are an independent implementation. No Daytile source, screenshots, icons, assets, reminder implementation, week view or other implementation materials are incorporated. The supplied local reference screenshot was inspected for the requested single-day layout and is not redistributed in the source ZIP.
