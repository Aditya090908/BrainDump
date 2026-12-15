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
| Local checks | Debug and release assembly, test APK assembly and 94 debug JVM tests passed. Six Android tests passed on a dedicated API 37 x86_64 emulator with both fixture flags enabled. No release unit test task is registered. |
| Lint | Both variants passed with 0 errors, 38 warnings and 4 hints each. Remaining findings include SDK-guarded haptic constants, font lookup, unused resources, dependency versions and Kotlin style. No baseline suppressions added. |
| Candidate | Signed release APK SHA-256 `ce37674d88d7b2529c7fddec9806f79f7d3249318133d2ccf988e68202112883`. Verified the release certificate, 16 KiB ZIP alignment, package, version, absent debug flag and absent internet permission. |

## Final review findings

- Three regression tests failed before the fixes. Overlapping weekly phrases could truncate the reminder title, a nonexistent local time during a DST gap silently shifted, and a missed recurring reminder could be stored twice while exact alarms were denied. The parser now preserves character offsets and rejects nonexistent times. Duplicate checks include overdue repeating reminders.
- With notifications and exact alarms denied on the test emulator, one request was stored and the duplicate was rejected. Granting access scheduled one alarm. After a real emulator reboot, the boot receiver rearmed it once and Android posted the notification. The grant, reboot and delivery checks were manual.
- A confirmed save now survives an activity recreation or tab change. The rotation test checked that the saved note occurred once. Room, preference timestamps and alarm registration remain separate operations. Process death can still interrupt them.
- The model loader checks the complete SHA-256 before native initialization and cancels pending verification during release. A different model variant with the same filename will fail verification. Tests cover invalid input and missing-model fallback. No existing model was changed.

## Signed upgrade and assistant

On a separate API 37 emulator, the checksum-verified published 2.1.0 APK saved one synthetic thought, `AtlasUpgradeFixture`. Installing the first signed 2.1.1 candidate in place preserved the installation timestamp, Library count, text and displayed note time. Subsequent fixes used same-version signed updates. Personal installations were excluded.

On a 720 × 1600 display, the missing-model instructions crowded the composer offscreen with the keyboard open. Moving them into the scrollable conversation area restored the field and Send button. The signed layout build answered “list reminders” with “No upcoming reminders.” without Gemma.

An isolated copy of the 584,417,280-byte model matched the source SHA-256 `1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be`. The layout build initialized LiteRT-LM in 2,668 ms and generated in 4,342 ms on one run. Gemma invented an upgrade plan from the single test word. The final summary code renders only numbered excerpts of the supplied context and bypasses generation for a single excerpt. Tests cover the exact input and malformed model selections. Extractive summaries can omit important content. Other generative tasks still require fact checking.

An earlier signed update returned “• (15 Dec 2026) AtlasUpgradeFixture” with no invented plan. With two notes it displayed one excerpt and both sources. After the attribution fix, the signed candidate installed in place, verified the existing model and displayed “Review the Atlas notes on Friday.” with only that source. Verification and initialization took 23.7 seconds and selection took 13.3 seconds on a slow emulator run. Measure startup on physical hardware before judging performance.

On the signed candidate, stopping a request and running another summary succeeded. At 720 × 1600, the composer and Send remained visible with the keyboard open. Closing the keyboard restored scope and shortcut controls. Android reported total PSS of 1,193,121 KB after generation and 79,953 KB after engine release. This single emulator observation cannot establish leak-free operation. Android System UI was briefly unresponsive during emulator startup.

## Repeat the checks

Use JDK 25, Android platform 37.0 and Build Tools 36.0.0 and 37.0.0. The workflow compiles the instrumentation APK. It does not execute device tests or receive signing credentials. [Run 49573012877](https://github.com/Aditya090908/BrainDump/actions/runs/49573012877) passed for the pre-review commit `e2ea159`. Check the run on the current PR head before merging.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:lintRelease :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease
```

Run instrumentation only on a fresh, dedicated API 37 test emulator without a model or personal data. Verify the AVD name and set `$serial` to its ADB serial. These opt-in fixtures write synthetic data and expect notifications to be denied. Use a separate device for release testing.

```powershell
adb -s $serial install app/build/outputs/apk/debug/app-debug.apk
adb -s $serial install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s $serial shell appops set com.example.braindump SCHEDULE_EXACT_ALARM deny
adb -s $serial shell am instrument -w -e syntheticFixture true -e deniedAlarmFixture true com.example.braindump.test/androidx.test.runner.AndroidJUnitRunner
adb -s $serial shell pm grant com.example.braindump android.permission.POST_NOTIFICATIONS
adb -s $serial shell appops set com.example.braindump SCHEDULE_EXACT_ALARM allow
```

For a fresh unsigned release output, set `JAVA_HOME` and `ANDROID_HOME` and run `.\tools\Sign-Release.ps1` in PowerShell 7 on the signing account. The script refuses to replace an existing APK. It verifies the expected signer before naming the output. Keep the key and a recoverable password backup outside Git. The DPAPI file depends on the original Windows profile. Independent key recovery has not been tested.

The synthetic alarm is due two minutes after creation. For manual recovery verification, check for one scheduled alarm, reboot the test emulator promptly, unlock it, and check for one delivery. Restore the emulator's original permission settings afterward.

## Remaining release gates

- On a dedicated arm64 test device, record the Android version, device model, APK digest, signer and initial note and reminder counts. Start with published 2.1.0 and synthetic fixtures. Install the signed candidate in place with `adb -s $serial install -r <signed-apk-path>`. Stop on a signature mismatch. Never uninstall, clear storage or replace an existing model. Verify 2.1.1 (4), the same notes, timestamps, reminders and model digest. Record each result and block release on any data loss, duplicate delivery or crash.

- Test the signed APK on a physical arm64 device with the existing model. Exercise initialization, a grounded answer with source checks, cancellation, retry, repeated loading and background memory pressure. Compare retained memory against 2.1.0. Earlier debug measurements raised a memory concern and cannot establish release performance.
- Check denied and granted notification and exact-alarm permissions, reboot, time-zone changes, repeated delivery, Doze and manufacturer battery controls. Test API 26 and a recent Android release. An accepted alarm does not prove notification delivery.
- Existing alarms keep an absolute instant across zone changes. A daily or weekly recurrence crossing a spring-forward gap can retain the shifted hour on later dates. Test both DST transitions and agree on wall-clock behavior before release.
- Check large libraries, screen reader navigation and large fonts. Confirm the local-only backup policy before distribution. Keep a separate copy of important content.
- Gemma can omit details or change dates. Retrieval is keyword-based, context is bounded and the transcript is process-local. Preflight checks the full model digest against the tested file. The published JNI libraries cover arm64 and x86_64. Do not promise native inference on 32-bit devices.
- The release build retains the project's existing optimization setting. R8, Play distribution, physical device compatibility and production crash rates remain unverified.
