# Raag Afterglow for Android

Native Kotlin Android app with a midnight navy and lavender interface, album artwork, Home/Search/Library navigation, a mini player and a full-screen player. It has no Python, Termux, local server or paid hosting dependency.

## Version 0.6

- Home shows recently played music, favourites and fully saved audio. History is recorded when audio actually starts, not just when a result is tapped.
- Search remembers the latest twelve distinct searches. Library supports favourites, offline filtering, local-file import, collection editing and removal.
- Android Media3 provides background playback, audio focus, media controls, seeking, a queue and automatic advance.
- Phone-only sign-in persists using an Android Keystore-wrapped library key. The password itself is never saved. Explicit sign-out removes the remembered session. Encrypted metadata remains readable with the original password.
- Automatic audio caching uses a stable song key rather than an expiring stream URL. Complete cached audio can replay without searching/resolving online again. The shared cache is limited to 512 MB and may evict older songs. Automatic full-file fills stop above 128 MB per recording. Only complete audio is labelled saved.
- Firebase Auth and Firestore metadata sync are prepared. They activate only when this app's Firebase client configuration is supplied. The current unconfigured build uses a phone-only account. See FIREBASE_SETUP.md.

The cache fills while the playback service is running and internet is available. Interrupted fills, skipped songs, storage limits or source failures can leave partial audio that is not available offline. Caching uses app-private storage, not exported MP3 files. Recordings remain in their source format. Cached audio is separate from the encrypted metadata and is not password-encrypted. Imported files stay in their original locations. Uninstalling or clearing data removes the account metadata and cached music.

Online extraction may stop working when a source changes and does not guarantee every song. No recording is bundled. Use recordings you are authorized to access. There is no account-cookie export, paid-service unlocking or DRM bypass.

## Install and build

Android 8.0 or newer. Download Raag.apk and use Android's installation flow. The review APK is debug-signed. CI signing keys can differ between builds, so installing a later APK may require uninstalling an older one, which removes its local data. This is a personal testing build, not a Play Store release.

Build from this directory using JDK 17, Android SDK 36 and Gradle 8.13. CI runs `gradle --no-daemon :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` and uploads an APK/source bundle after checks pass. It does not publish releases. Android build tools are not installed in the ChatGPT execution environment. Compilation, lint and unit-test results come from CI. Physical-device playback, offline replay, Keystore restoration and configured Firebase sync require device testing.

The previous phone-only encrypted library format is read with backward-compatible defaults. Older web/Termux libraries are not automatically migrated. A Firebase profile is separate from a phone-only account.

## License

GPL-3.0. Source and the GPL text are included. Components include NewPipeExtractor, Media3, Jetpack Compose, Coil, Firebase and OkHttp, each retaining its respective notices.

- https://developer.android.com/kotlin/first
- https://developer.android.com/media/media3
- https://firebase.google.com/docs/android/setup
- https://github.com/TeamNewPipe/NewPipeExtractor
