# Releasing to Google Play

Requirements below were checked against Google's documentation on 25 December 2026.

## 1. Create the upload key (once)

```bash
keytool -genkeypair -v -keystore ~/despertador-upload.jks -alias upload \
  -keyalg RSA -keysize 4096 -validity 10000
```

Back up the file and its password outside this machine. Then create `keystore.properties` in the repository root. Git ignores it.

```properties
storeFile=/home/you/despertador-upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

Worktrees do not get this file, so build releases from a checkout that has it. Without it the bundle is unsigned, and Play rejects it.

## 2. Build the bundle

For every release after the first, raise `versionCode` and `versionName` in `app/build.gradle.kts` and add `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt`.

```bash
./gradlew testReleaseUnitTest lintRelease bundleRelease
```

Upload `app/build/outputs/bundle/release/app-release.aab`. Unit tests do not cover ringing, so first fire an alarm on a locked device with the release build (see `CLAUDE.md`).

## 3. Play Console

`applicationId` can never change after the first upload.

**Store listing:** text and images are in `fastlane/metadata/android/en-US/`.

**App content:**

| Form | Answer |
|---|---|
| Privacy policy | `https://github.com/jgc31416/alarma-despertador/blob/main/PRIVACY.md` (must be on `main` first) |
| Ads | No |
| App access | All functionality is available without special access |
| Data safety | No user data collected or shared |
| Exact alarms (`USE_EXACT_ALARM`) | The app is an alarm clock |
| Full-screen intent | Core functionality is an alarm; request automatic granting |
| Foreground service, if asked about `systemExempted` | See below |

Suggested foreground service text:

> Despertador is an alarm clock. When an alarm the user has set goes off, the service plays the alarm sound until the user taps Snooze or Dismiss, or for at most 10 minutes. If it were deferred or interrupted, the user would not wake up on time.

If a video is requested, show setting an alarm, locking the phone, the alarm ringing, and dismissing it.

`systemExempted` is the service type Android documents for apps that hold an exact-alarm permission. `mediaPlayback` is for playback the user starts, which an alarm is not.

**Testing:** personal developer accounts created after 13 November 2023 must run a closed test with at least 12 testers opted in for 14 days in a row before they can apply for production access.
