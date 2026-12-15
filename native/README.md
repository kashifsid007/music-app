# Raag native Android

This replaces the browser-and-Termux architecture with an Android APK written in Kotlin. The app uses Jetpack Compose, Android Media3/ExoPlayer, and NewPipeExtractor, a Java library. It has no Python runtime, Termux requirement, local HTTP server, Node.js requirement or paid hosting dependency.

## Included behavior

- Native Home, Discover, Library and Favourites screens.
- Username/password creation and encrypted library metadata on the phone.
- In-app online search and audio playback through a Java extractor.
- Android media service for background playback, audio focus and system media controls.
- Add audio from the phone using the Android document picker.
- Favourites, collection labels, title editing, removing library entries, seeking and manual previous/next controls.

Online audio is streamed in its available format. This edition does not convert tracks to MP3 or save online audio for offline playback. Local files can play offline. Selecting a track resolves a fresh playback URL. Source changes or restrictions can prevent playback. Native code does not guarantee access to every recording or eliminate the source's usage terms.

The native library is separate from the earlier web/Termux library. Existing entries are not migrated automatically. Files selected from the phone remain in their original locations. The library password encrypts metadata, not the original audio files. There is no cloud sync, recovery email or password reset. Android app backup is disabled. Uninstalling or clearing app data removes the library metadata.

## Installing a build

Use the APK attached to a successful Native Android APK workflow run for review. It is a debug-signed personal testing build for Android 8.0 or newer. Download and open the APK to use Android's installation flow. No command-line setup is required on the phone. The app does not need to be placed in Downloads after installation.

A testing APK can change signing keys across CI builds. Installing a later build may require uninstalling the earlier one, which removes its app data. This is a development build, not a Play Store release.

## Building

Open this native directory in Android Studio, with JDK 17, Android SDK 36, Gradle 8.13 and the versions pinned in the Gradle files. The repository's Native Android APK workflow installs the build tools, compiles the APK, runs unit tests and lint, and uploads the build as a workflow artifact after checks pass. It does not publish a GitHub release.

The build tools are not installed in the local ChatGPT execution environment. CI results establish whether compilation and unit checks passed. Physical-device playback and live source availability require separate testing. Do not describe the app as working perfectly on every Android device.

## Licenses and sources

The native app is distributed under GPL-3.0 because it integrates NewPipeExtractor. The complete source and GPL text are included. NewPipeExtractor remains maintained by TeamNewPipe. AndroidX Media3, Compose and OkHttp retain their own respective licenses. No recording is bundled.

- https://developer.android.com/kotlin/first
- https://developer.android.com/compose
- https://developer.android.com/media/media3
- https://github.com/TeamNewPipe/NewPipeExtractor

Independent extraction is outside the official YouTube API integration and can be incompatible with the source's terms. Use recordings you have permission to access. No account-cookie export, paid-service unlocking or DRM bypass is provided.
