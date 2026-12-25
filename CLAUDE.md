# Despertador

Native Android alarm clock. Spec: `docs/spec.md`. Domain terms: `CONTEXT.md`.

## Work in your own worktree

Several sessions work on this repo at once, and sharing one directory has caused broken builds and mixed-up edits. The user's standing instruction: before your first file edit, move into your own git worktree. Use the `EnterWorktree` tool with a name for the task, or, without that tool:

```bash
git fetch origin && git worktree add -b <task> .claude/worktrees/<task> origin/main
```

- If you are already in a linked worktree, stay there. Questions that need no edits can be answered from the main checkout.
- A worktree starts from `origin/main`, without uncommitted work from the main checkout. If the task depends on such work, ask the user to commit it first.
- Edit, build and commit inside the worktree, using its paths. The main checkout belongs to the user.
- `ANDROID_HOME` replaces `local.properties`, and the shared build cache makes the first build take about 10 s. `keystore.properties` is not copied, so release builds there are unsigned.
- Finish with the work committed on the worktree's branch, and tell the user the branch name. Remove the worktree only once its branch is merged or the user agrees.

## Tight dev loop

Expected timings on the dev laptop. If a step is several times slower, look for contention first (below).

| Step | Time |
|---|---|
| Rebuild after a one-file change | 2 s |
| Unit tests, incremental | 4 s |
| Full build from a fresh checkout | 35 s |
| Emulator boot from snapshot | 14 s |
| Install, fire an alarm, inspect | 20 s |

### Build

```bash
./gradlew --offline assembleDebug testDebugUnitTest
```

Drop `--offline` only after changing dependencies. Run lint (`lintDebug`) once before committing: it dominates build time. The caches in `gradle.properties` are what make rebuilds fast.

### Emulator

Boot once per session, as a background task, and keep it running between installs:

```bash
~/Android/Sdk/emulator/emulator -avd Medium_Phone_API_37.0 -port 5584 \
  -read-only -no-snapshot-save -no-window -no-audio -gpu host -cores 4
```

- `-read-only` discards all changes on exit, so clock and permission changes are safe, and other instances can share the AVD.
- `-gpu host` and booting from the snapshot are the speedup. `-no-snapshot` (cold boot) and `-gpu swiftshader_indirect` cost minutes.
- `-no-audio` mutes only the host. Playback still shows in `dumpsys audio`.

### Fire an alarm

Unit tests do not cover the service, the receiver or the ringing screen, so changes there need this check. Move the clock to just before an enabled alarm instead of waiting for it:

```bash
export ANDROID_SERIAL=emulator-5584
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm grant com.despertador android.permission.POST_NOTIFICATIONS
adb shell settings put global auto_time 0
adb logcat -b all -c
adb shell input keyevent SLEEP   # lock screen: the ringing screen should wake the device
adb shell 'cmd alarm set-time $(date -d "2026-12-28 07:29:50" +%s)000'
sleep 20
adb logcat -b crash -d
adb shell dumpsys audio | grep state:started
adb shell dumpsys activity activities | grep -m1 ResumedActivity
```

Passes when the crash log has no `com.despertador` entry, one `USAGE_ALARM` player is started, and `RingingActivity` is resumed.

- The AVD snapshot holds one alarm: 07:30, Mondays and Tuesdays only. Replace the example date with the next Monday or Tuesday after the emulator's current date (`adb shell date`).
- For each repeat, move forward to the next matching day. Going back to a date already used can miss the alarm.
- Test Snooze in real time: any clock change makes `BootReceiver` re-arm every alarm from the database, which replaces a pending snooze.
- `pm grant` hides the notification prompt. To test a fresh install, use `pm revoke` instead: without the permission, the alarm rings with no screen to dismiss it.

### Contention

All worktrees share the machine's CPU and emulators. Before a slow or surprising build, check `adb devices` and `pgrep -af GradleWrapperMain`.

- Builds in one directory queue on the same Gradle lock; builds in separate worktrees do not.
- Give each session its own emulator `-port`, and stop only the emulators you started.

## Media3 traps

- `USAGE_ALARM` requires `handleAudioFocus = false`. With `true`, ExoPlayer throws as it is built and every alarm crashes. `docs/research/audio-playback-caching.md` recommends `true`; it is wrong. `AlarmPlaybackService` requests focus itself.
- ExoPlayer cannot open `Settings.System.DEFAULT_ALARM_ALERT_URI`: it fails silently. Resolve the real URI with `RingtoneManager`.
