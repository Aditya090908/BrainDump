# BrainDump 2.1.1 review build

**15 December 2026 · version code 4 · publication on hold**

## Release baseline

GitHub `master` and `v2.1.0` pointed to `e81f3f40b751b45f47cdf58995f33fc5e1c150e5`. The other remote branch, `codex/phase-3-7-second-brain`, pointed to `0fb5d37`. The original working directory had local edits, validation notes, performance captures and a stash. This branch started from a fresh clone of master. No files from the dirty checkout were used as source. GitHub returned no open issues at inspection.

The published APK matched GitHub's SHA-256 digest, `b7f9fe3c718195b2d94741894b79209aa695715a8c71d93e9ae4fab619627be4`. Its signing certificate matches the existing local private key. The v2.0.0 debug APK used a different key. Do not uninstall it to test this upgrade.

## Changes and checks

| Area | Evidence |
|---|---|
| Reminders | Daily and weekly catch-up uses calendar dates without a 400-interval cutoff. Tests cover a 16-year gap and an intervening DST change. Expired requests no longer block another relative reminder. |
| Drafts | Draft edits and dismissal survive activity recreation. Changing the text resets the choice. A Compose test covers dismissal, recreation and new text. |
| Assistant | If the model fails to load, deterministic reminder proposals and upcoming lists remain available. Generation stays disabled. A proposal still needs confirmation. JVM tests cover routing. |
| Privacy | Blocked-notification diagnostics omit the title. Android backup and transfer rules exclude app data including the external model. Existing files are untouched. This removes automatic recovery options. There is no in-app export or restore function. |
| Storage | Package `com.example.braindump`, file `brain_dump_database`, schema 3 and Room hash `bb1959fe41e40f787f2d6bbcd502c045` are unchanged. An Android test migrates a synthetic v2 database, checks the original row, inserts a reminder, reopens the database and checks completion. |
| Tooling | Lifecycle 2.11.1 restored two skipped lint checks. Espresso 3.7.0 and AndroidX JUnit 1.3.0 resolved an input API error on Android 37. |
| Local checks | Debug and release assembly, test APK assembly and 89 debug JVM tests passed. Three Android tests passed on a dedicated API 37 x86_64 emulator before the final assistant layout and summary changes. No release unit test task is registered. |
| Lint | Both variants passed with 0 errors, 38 warnings and 4 hints each. Remaining findings include SDK-guarded haptic constants, font lookup, unused resources, dependency versions and Kotlin style. No baseline suppressions added. |
| Candidate | Signed release APK SHA-256 `e16db3ffacc2cdfb9e7ba20f60da8e5903bd4fc04fd3ed4c2cdea00e11881a43`. Verified the release certificate, 16 KiB ZIP alignment, package, version, absent debug flag and absent internet permission. |

## Signed upgrade and assistant

On a separate API 37 emulator, the checksum-verified published 2.1.0 APK saved one synthetic thought, `AtlasUpgradeFixture`. Installing the first signed 2.1.1 candidate in place preserved the installation timestamp, Library count, text and displayed note time. Subsequent fixes used same-version signed updates. Personal installations were excluded.

On a 720 × 1600 display, the missing-model instructions crowded the composer offscreen with the keyboard open. Moving them into the scrollable conversation area restored the field and Send button. The signed layout build answered “list reminders” with “No upcoming reminders.” without Gemma.

An isolated copy of the 584,417,280-byte model matched the source SHA-256 `1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be`. The layout build initialized LiteRT-LM in 2,668 ms and generated in 4,342 ms on one run. Gemma invented an upgrade plan from the single test word. The final summary code renders only numbered excerpts of the supplied context and bypasses generation for a single excerpt. Tests cover the exact input and malformed model selections. Extractive summaries can omit important content. Other generative tasks still require fact checking.

The final signed APK was installed in place on the same emulator. The one-note result was “• (15 Dec 2026) AtlasUpgradeFixture” with no invented plan. With a second synthetic note, the model selected “Review the Atlas notes on Friday.” and the app displayed that excerpt with its date and both sources. Initialization took 2,413 ms and multi-note selection took 2,870 ms on that run. These timings do not predict physical device performance.

## Repeat the checks

Use JDK 25, Android SDK 37 and Build Tools 37.0.0. The workflow compiles the instrumentation APK. It does not execute device tests or receive signing credentials. Its hosted run remains unverified.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease
```

Run instrumentation only on a dedicated test emulator. Set `$serial` to that emulator's ADB serial after verifying its AVD name and that it has no personal installation.

```powershell
adb -s $serial install app/build/outputs/apk/debug/app-debug.apk
adb -s $serial install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $serial shell am instrument -w com.example.braindump.test/androidx.test.runner.AndroidJUnitRunner
```

For a fresh unsigned release output, set `JAVA_HOME` and `ANDROID_HOME` and run `.\tools\Sign-Release.ps1` in PowerShell 7 on the signing account. The script refuses to replace an existing APK. It verifies the expected signer before naming the output. Keep the key and a recoverable password backup outside Git. The DPAPI file depends on the original Windows profile. Independent key recovery has not been tested.

## Remaining release gates

- Test the signed APK on a physical arm64 device with the existing model. Exercise initialization, a grounded answer with source checks, cancellation, retry, repeated loading and background memory pressure. Compare retained memory against 2.1.0. Earlier debug measurements raised a memory concern and cannot establish release performance.
- Check denied and granted notification and exact-alarm permissions, reboot, time-zone changes, repeated delivery, Doze and manufacturer battery controls. Test API 26 and a recent Android release. An accepted alarm does not prove notification delivery.
- Check large libraries, screen reader navigation and large fonts. Confirm the local-only backup policy before distribution. Keep a separate copy of important content.
- Gemma can omit details or change dates. Retrieval is keyword-based, context is bounded and the transcript is process-local. Preflight checks file size and header only. The published JNI libraries cover arm64 and x86_64. Do not promise native inference on 32-bit devices.
- The release build retains the project's existing optimization setting. R8, Play distribution, physical device compatibility and production crash rates remain unverified.
