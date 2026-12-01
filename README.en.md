# Quick Recorder

[简体中文](README.md)

A private, on-device counter app for Android 16. Record an event with one tap, add a note later, review counts, and export your data. Built with Material Design 3; supports Android 13 and later.

## Features

- Create multiple counters with **Add counter** on the home screen. Quickly edit each counter’s name and purpose.
- Tap **＋** on a counter card or **Record now** on its detail page to save the current time. Add or edit a note, or remove an accidental entry.
- Review today’s, last seven days’, and lifetime totals, plus a combined timeline.
- **Delete counter** is available on each counter’s detail page. After confirmation, the counter and its entries are deleted and its Quick Settings bindings are cleared.
- Add up to three Android Quick Settings tiles to record events without opening the app.
- Import JSON backups, export restorable JSON, or create a readable Markdown report.
- Data stays on your device. Uninstalling the app removes local data; export a JSON backup before switching phones or uninstalling.

## Quick Settings tiles

In the app, open **Settings → Quick button 1, 2, or 3** and choose a counter for that slot. Follow Android’s prompt to add the tile. If no prompt appears, open the Quick Settings panel, enter edit mode, and add a Quick Recorder tile. Steps and tile appearance vary by device.

## Build an APK

On GitHub, open **Actions → Build Android APK → Run workflow**, select the `feat/android16-quick-recorder` branch, then download the `quick-recorder-apk-*` artifact from the run. Extract and install `quick-recorder-android16.apk`. Commits to this branch also trigger a build.

This development build uses a fixed debug signing key stored in the repository, so later builds from this branch can update it. Use your own private release key before publishing to an app store.

## Build locally

You need JDK 21, Android SDK Platform 36, and Build Tools 35.0.0. Set `ANDROID_HOME` or configure `sdk.dir` in `local.properties`, then run:

```sh
bash ./gradlew assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.
