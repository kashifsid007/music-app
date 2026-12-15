# Raag mobile

An installable personal music web app for phones. It runs on static hosting with no subscription, Python server or paid API. The repository name is `music-app`. Raag is the display name.

## What is included

- A layout for mobile with Home, Discover, Library and Favourites.
- One device-local username and password. AES-GCM encrypts library metadata and imported audio in IndexedDB. PBKDF2 derives the encryption key. The password and key are never saved.
- Import local recordings, play them offline, seek, skip and favourite them. Maximum import size is 60 MB per file. Codec support and background audio depend on the browser and OS.
- Search YouTube in a separate tab, save video links, and use the official embedded player. Ads, embedding restrictions and regional availability still apply. Closing or backgrounding the YouTube player stops it.
- Collections, text search and editing.
- A web app manifest, icons, offline app shell and installation instructions.
- GitHub Actions checks and Pages deployment.

This version is a progressive web app (PWA). It can be added to a phone's Home screen. It does not include an Android APK or an iOS App Store package. It contains no music catalogue or paid-service access.

## Run locally

Install Node.js 22 or newer for development and Python 3 to serve the static files.

```sh
npm ci
npm start
```

Open `http://localhost:4173` on the development computer. Password encryption and service workers require HTTPS or localhost. For a phone, use the HTTPS Pages deployment. Opening files directly or opening an HTTP LAN address will not provide the required browser features.

## Deploy with GitHub Pages

1. Create a repository named `music-app`. GitHub Free supports Pages for public repositories. A public repository exposes the application code. Personal audio and account data stay in the browser and must never be committed.
2. Push this project to the repository's `main` branch.
3. In the repository, open Settings → Pages → Build and deployment → Source, and choose GitHub Actions.
4. Open Actions and run `Test and deploy Raag`, or push another commit. Unit, interface and browser tests must pass before deployment.
5. Open the deployed HTTPS address reported by the deployment job. Project-relative asset paths support `https://OWNER.github.io/music-app/`.

GitHub Pages cannot run the previous Python app. This edition uses browser storage and static files to work on Pages. The website is publicly reachable. A password unlocks only the local library on each device. This is not hosted account authentication or owner-only website access.

## Install on a phone

- Android, Chrome. Open the deployed link and choose Install app or Add to Home screen from the menu.
- iPhone, Safari. Open the link, tap Share and choose Add to Home Screen.

Browser and OS versions can affect installation. Installing the PWA uses no app-store account. Keep the same browser and origin to retain the device library.

## Storage and privacy

Each device has its own encrypted library. There is no cloud sync, recovery email or password reset. Keep original recordings backed up. Browser storage can be evicted or cleared, especially in private mode. The Settings button can request persistent storage, which the browser may decline. Clearing site data removes the local account and imported files.

Unlocking decrypts files into memory for playback. Locking stops playback and discards the key. This project has not received an independent security audit. A password does not grant rights to any music source. YouTube requests are made only when searching or opening a video. See the privacy explanation in the app.

There is no secret key in this source, no tracking service and no backend. Never add passwords, imported music or account databases to the Git repository.

## Checks

```sh
npm run check
npm test
npx playwright install chromium
npm run test:browser
```

Unit tests cover encrypted data round trips, tamper detection, wrong passwords, file storage and permitted video URLs. A DOM integration test exercises signup, saved links, favourites, editing, safe rendering and locking. The Playwright test exercises a phone-sized browser, audio import, playback readiness, persistence and offline reopening.

During development in ChatGPT, syntax checks and all unit/interface tests were run. Full browser testing could not launch because the environment denied the browser binary download. Live YouTube playback, installation on physical phones and GitHub deployment have not been verified. The browser test is included in CI and blocks deployment if it fails.

## Files

`app/` contains the complete application. `vault.js` handles encrypted storage. `main.js` implements interface and playback. `sw.js` caches only app assets. `tests/` contains verification. `.github/workflows/pages.yml` contains deployment.

## Official references

- https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages
- https://developer.mozilla.org/en-US/docs/Web/Progressive_web_apps/Guides/Making_PWAs_installable
- https://developers.google.com/youtube/terms/developer-policies
