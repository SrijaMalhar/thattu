# Finale runbook: build, sign and install on the iQOO 16

One page of operational steps to get the prototype build onto the phone fast and keep the HackTracker
trace clean. The schedule lives in [finale-plan.md](finale-plan.md); this is the "how to run the
commands" companion for hours 0 to 2.

## What you need on your machine

- JDK 17 (the build targets Java 17).
- Android SDK with platform 35 installed (compileSdk and targetSdk are 35).
- The Gradle wrapper is pinned to 8.14.3, so you do not install Gradle yourself; use `./gradlew`.
- `adb` and `apksigner` from the Android SDK `platform-tools` and `build-tools`, on your PATH.

Android Studio is optional. Everything below runs from a terminal.

App facts, for reference:

| Field | Value |
| --- | --- |
| Application id | `com.srijamalhar.thattu` |
| Version | 0.1.0 (versionCode 1) |
| Min Android | 10 (minSdk 29) |
| Modules | `:core` (pure Kotlin) and `:app` (Compose) |

## 1. Confirm the code is green

```
./gradlew :core:test
```

That runs the Kotlin core suite, the part that has been kept green throughout the prototype round. The
JS web demo and Python checks run in CI on GitHub, so you do not need them to build the phone app.

## 2. Build the APK

The fastest path for a working demo is the debug APK, which Gradle signs with the debug key
automatically:

```
./gradlew :app:assembleDebug
# output: app/build/outputs/apk/debug/app-debug.apk
```

For a release APK you sign yourself (the release build type has no signing config, so it comes out
unsigned):

```
# one time: make a keystore
keytool -genkeypair -v -keystore thattu-release.jks \
  -keyalg RSA -keysize 2048 -validity 10000 -alias thattu

# build the unsigned release
./gradlew :app:assembleRelease
# output: app/build/outputs/apk/release/app-release-unsigned.apk

# sign and verify
apksigner sign --ks thattu-release.jks \
  --out app-release.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk
apksigner verify --verbose app-release.apk
```

Keep `thattu-release.jks` and its password safe and out of git. For the finale the debug APK is enough;
sign a release only if you want the "installed from a signed build" line in the pitch.

## 3. Put the phone in developer mode

1. Settings, About phone, tap Build number seven times.
2. Settings, System, Developer options, turn on USB debugging (and Wireless debugging if you want no
   cable).

## 4. Install on the iQOO 16

Over USB:

```
adb devices            # the phone should appear as "device", not "unauthorized"
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Wireless, handy during a 30-hour build:

```
adb pair <phone-ip>:<pair-port>     # code is under Wireless debugging, Pair device with code
adb connect <phone-ip>:<debug-port>
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`-r` reinstalls over an existing copy and keeps its data, so you can push new builds all weekend without
uninstalling.

## 5. Record the baseline (HackTracker hours 0 to 2)

Before you touch anything, note a clean baseline so the judges' trace has a clear before and after:

```
adb shell dumpsys battery | grep -E "level|temperature"
adb shell dumpsys meminfo com.srijamalhar.thattu | head -5
```

Hold to the clean-trace rules from the finale plan: sensors run only during a test, no busy loops, NPU
before CPU, and one background job (the day-30 RERA reminder).

## 6. Verify the demo runs on the phone

Walk the app once and confirm each flow opens:

- [ ] Tenancy screen loads.
- [ ] Crack and ponding tests run and show a score.
- [ ] A finding seals into the evidence vault (key attestation plus trusted time).
- [ ] The report bundle exports and its QR verifies.
- [ ] The Kannada RERA notice renders.
- [ ] Record taps screen captures and exports a dataset zip.

To confirm the AI features end to end, paste your reskill-console key into the browser demo pages
(`assistant.html`, `notice.html`, `compare.html`) and run one report through each.

## Troubleshooting

| Symptom | Fix |
| --- | --- |
| `adb devices` shows "unauthorized" | Unlock the phone and accept the debugging prompt. |
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | A different signing key is already installed. Run `adb uninstall com.srijamalhar.thattu`, then install again. |
| `SDK location not found` | Set `ANDROID_HOME`, or add a `local.properties` with `sdk.dir=/path/to/Android/sdk`. |
| Gradle wants a different JDK | Point `JAVA_HOME` at a JDK 17. |
| Wireless `adb connect` refused | Re-pair. The debug port changes each time Wireless debugging restarts. |
