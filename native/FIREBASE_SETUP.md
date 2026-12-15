# Connect the cloud account

This app's cloud integration is prepared but no Firebase project or database is provisioned by the source alone. Raag starts with an encrypted phone-only account until you import an Android client configuration.

1. Connect Firebase and select the intended project. Keep the project on the no-cost Spark plan. Do not enable billing or Cloud Storage for this feature.
2. Register Android package `com.raag.music`. Get its `google-services.json` Android client configuration. This is client configuration, never a service account or private key.
3. Enable Authentication > Email/Password. Create Cloud Firestore in production mode and choose the desired region. Deploy `firestore.rules` from this directory. Do not use public test-mode rules.
4. Put `google-services.json` in Downloads on your Android phone. In Raag, tap **Connect Firebase** on the sign-in screen or in your profile. Select the JSON file. Raag reopens with email sign-in.
5. Sign in or create an email/password account. Check that the app stays signed in after reopening and that song history appears on another phone using the same project file and account.

The app saves the Android client configuration in its private storage. Developers can also put `google-services.json` in `native/app/` before building to preconfigure their own APK. The file is gitignored.

Firestore stores per-account song IDs/URLs, titles, artists, artwork URLs, favourites, collections, play counts, last-played timestamps and the latest twelve searches. Android document-picker URIs and audio bytes are not uploaded. Each phone fills its own audio cache. A new device needs internet to stream/cache its songs again.

Firebase Authentication keeps the SDK session across ordinary launches. A new device, explicit sign-out, clearing app data, reinstalling, or invalidated credentials can require another login. Passwords are handled by Firebase Authentication and never stored in Firestore. The app also supports reset-password emails after cloud setup.

A phone-only library and each cloud profile have separate encrypted local stores. The old phone-only account is retained but is not automatically migrated into a new cloud identity. Firebase SDK data persistence has its own app-private storage. Imported audio files and cached audio are not encrypted by the library password.

Metadata sync uses one document per song and one bounded searches document, reducing writes. Firebase free quotas still apply. Firestore conflict resolution uses client update timestamps and last-write merging, so simultaneous edits on phones with incorrect clocks can conflict. There is no paid storage requirement for metadata-only sync. Cloud services and rules have not been live-tested until a project is connected.
