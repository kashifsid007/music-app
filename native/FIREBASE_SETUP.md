# Connect the cloud account

This app's cloud integration is prepared but no Firebase project or database is provisioned by the source alone. The APK works with an encrypted phone-only account when client configuration is absent. There is no fabricated cloud login.

1. Connect Firebase and select the intended project. Keep the project on the no-cost Spark plan. Do not enable billing or Cloud Storage for this feature.
2. Register Android package `com.raag.music`. Get its `google-services.json` Android client configuration. This is client configuration, never a service account or private key.
3. Enable Authentication > Email/Password. Create Cloud Firestore in production mode and choose the desired region. Deploy `firestore.rules` from this directory. Do not use public test-mode rules.
4. Supply the JSON to the Android build as `native/app/google-services.json`. The Gradle build reads only its Android app ID, project ID and client API key into BuildConfig. The file is gitignored. CI can receive the client config through a repository variable named `RAAG_FIREBASE_CONFIG` without publishing its file in the source ZIP.
5. Rebuild and install, create an email/password account, then verify sign-in restoration after force-stop, history sync on a second device, offline changes and user isolation with the deployed rules.

Firestore stores per-account song IDs/URLs, titles, artists, artwork URLs, favourites, collections, play counts, last-played timestamps and the latest twelve searches. Android document-picker URIs and audio bytes are not uploaded. Each phone fills its own audio cache. A new device needs internet to stream/cache its songs again.

Firebase Authentication keeps the SDK session across ordinary launches. A new device, explicit sign-out, clearing app data, reinstalling, or invalidated credentials can require another login. Passwords are handled by Firebase Authentication and never stored in Firestore. The app also supports reset-password emails after cloud setup.

A phone-only library and each cloud profile have separate encrypted local stores. The old phone-only account is retained but is not automatically migrated into a new cloud identity. Firebase SDK data persistence has its own app-private storage. Imported audio files and cached audio are not encrypted by the library password.

Metadata sync uses one document per song and one bounded searches document, reducing writes. Firebase free quotas still apply. Firestore conflict resolution uses client update timestamps and last-write merging, so simultaneous edits on phones with incorrect clocks can conflict. There is no paid storage requirement for metadata-only sync. Cloud services and rules have not been live-tested until a project is connected.
