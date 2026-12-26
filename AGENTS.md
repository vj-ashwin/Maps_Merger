# AGENTS.md

Instructions for AI coding agents working on **TripSync** in the repository
`vj-ashwin/Maps_Merger` (branch `main`). The repo name is historical; the product is TripSync.

## 1. Read first

Before writing code, read:

1. [`PLAN.md`](./PLAN.md) — scope, architecture, data model, security rules, free-tier budget, risks.
2. [`PROMPT.md`](./PROMPT.md) — the master prompt and one prompt per phase.
3. [`README.md`](./README.md) — setup, structure, commands, troubleshooting.

`PLAN.md` and `PROMPT.md` are the **source of truth**.

> **Never edit `PROMPT.md`.** Edit `PLAN.md` only to record an improvement the user has asked for
> (its phase in section 5, the log in section 11, and any section it changes). Not for typos or
> reformatting. If a requirement looks wrong or impossible, raise it with the user. Agent guidance
> belongs only in this file. Where `PLAN.md` and `PROMPT.md` differ, `PLAN.md` wins.

## 2. Project identity

| Item | Value |
| --- | --- |
| Product name | TripSync |
| Repository | `vj-ashwin/Maps_Merger` |
| Android package / namespace | `com.vjashwin.tripsync` |
| Platform | Native Android, Kotlin, Jetpack Compose, Material 3 |
| Architecture | MVVM, `ViewModel` + `StateFlow`, repositories |
| minSdk / targetSdk / compileSdk | 26 / 36 / 36 |
| Language level | JVM 17 |
| Build | Gradle 9.6.0 wrapper, AGP 9.5.3, Kotlin 2.5.0 |
| Backend | Firebase Spark plan: Auth (Google) + Realtime Database only |

## 3. Current state

- Phases 0 and 1 are done; the user tested Phase 1 on a phone and approved it.
- Phases 2 (rooms) and 2A (easier rooms, plus 2AA offline refresh) are done; the user tested and approved them.
- Phase 3 (live map, location service) is done; the user tested and approved it.
- `app/google-services.json` is supplied by the user, is git-ignored, and is **not** committed.
  The `com.google.gms.google-services` plugin is applied only when that file exists.
- The Android SDK path is set in the git-ignored `local.properties`.
- AGP was upgraded with `android.builtInKotlin=false` and `android.newDsl=false` in
  `gradle.properties`. These are compatibility settings; do not remove them without migrating.
- Library versions are held to ones that support `compileSdk 36`. Newer AndroidX releases need
  SDK 37, so do not bump them without asking.
- The current database rules are in `README.md`. The phone remembers its room code
  locally.
- `apikeys.md` is the user's private file: never open or commit it.
- Phases 3A, 3B and 3C are done; the user tested and approved them. Phase 3D (optional Google map) is approved and merged. Phases 4
  and 4A are done and approved. Phase 4B (UI improvements) is done and approved.

## 4. Non-negotiable constraints

Violating any of these is a defect, even if the code works:

1. **Free only.** Firebase Spark plan. Never enable billing, never add a service that requires a
   credit card, never suggest upgrading to Blaze.
2. **No Google Maps SDK, no maps API key, no `maps-compose`, no Maps/Places/Directions/Routes
   APIs.** The map is MapLibre Native + OpenFreeMap. Navigation opens the phone's Google Maps app
   through an intent (`google.navigation:q=lat,lng`, fallback `geo:`).
3. **No server code.** No Cloud Functions, no Firebase Storage, no server-sent FCM push, no
   external backend. Notifications are produced locally from listeners inside the foreground
   service.
4. **Realtime Database only for live data.** Do not move locations to Firestore.
5. **Background tracking is mandatory.** Use a foreground service with
   `foregroundServiceType="location"`, a persistent notification, and the full Android 10–15
   permission order: foreground location -> background location -> `POST_NOTIFICATIONS`.
6. **No scraping and no keyed services.** OpenFreeMap tiles have no key; place search tries Android
   `Geocoder` first, then Nominatim, only on explicit submit at max 1 request/second with a
   descriptive `User-Agent`. Never scrape notebook/Google/OSM pages.
7. **Secrets never enter the repo.** `google-services.json`, keystores, `local.properties`, and
   signing properties stay git-ignored. Never hardcode a key or invent a Firebase config.

## 5. Operating rules

1. **One phase at a time.** Do only the phase the user asked for. Do not start Phase N+1.
2. **Stop after each phase.** Report what was built, how to test it on a real phone, and every
   manual step (Firebase console, SHA-1, permissions). Then wait for explicit approval.
3. **Plan before coding.** List the files to create/change, then implement. Keep the plan short.
4. **Ask, do not guess.** Stop for values only the user can provide: package name (already set),
   SHA-1, `google-services.json`, Firebase project IDs, device/Android version when debugging.
5. **No scope creep.** Deferred items stay out: iOS, web, Play Store, Google Maps SDK, billing,
   private chats, in-app routing, OCR of documents, etc.
6. **Leave the repo buildable.** At the end of a phase, `assembleDebug` must succeed on a machine
   with the SDK and `google-services.json`, and the phase flow must be manually testable.
7. **Escalate before architectural changes** not covered by `PLAN.md`: new dependencies that
   define a boundary (routing/voice/DI/map providers), changing the database schema or rules
   model, adding a new cloud service, changing the package name, or adding new OAuth scopes.
8. **`PROMPT.md` is read-only.** `PLAN.md` changes only as described in section 1.

### Approval and commit workflow (every phase)

1. Code only the current phase.
2. Report **what was built** and **what to test locally**, including manual steps. Then stop.
3. Do not commit until the user has tested locally and approved. Then commit as
   `Phase X completed`.
4. Improvements the user asks for become sub-phases `XA`, `XB`, `XC`, and so on. If they are
   requested along with approval of Phase X, commit `Phase X completed` first.
5. Record each improvement in `PLAN.md` before coding it.
6. Each sub-phase follows steps 1 to 3 and is committed as `Phase XA completed`.

Never commit secrets or unrelated files. Do not push unless the user asks.

## 6. Required package layout

Do not collapse everything into a shared `utils` blob. Create these packages as each phase needs
them:

```
com.vjashwin.tripsync/
├─ MainActivity.kt
├─ TripSyncApp.kt            // Application class, created when Firebase needs it
├─ data/
│  ├─ auth/                  // Firebase Auth + Credential Manager sign-in
│  ├─ rooms/                 // room, members, destination, regroup
│  ├─ location/              // location writes and listeners
│  ├─ chat/                  // text and voice messages
│  └─ model/                 // plain data classes, no Firebase types leaking into UI
├─ service/                  // LocationForegroundService and notification helpers
├─ map/                      // TripMap composable, style constant, marker rendering
├─ search/                   // Nominatim client (+ Geocoder fallback)
├─ ui/
│  ├─ screens/               // Login, Home, CreateRoom, JoinRoom, Map, Chat, Settings
│  ├─ components/            // small reusable composables
│  └─ theme/                 // Color.kt, Theme.kt, Type.kt
└─ util/                     // only genuinely generic helpers (time formatting, constants)
```

Add a package only when it has real content. Name files after what they export.

## 7. Build and verification

```powershell
# Windows PowerShell (from repo root)
.\gradlew.bat assembleDebug        # build
.\gradlew.bat installDebug         # install on a connected phone/emulator
.\gradlew.bat signingReport        # debug/release SHA-1 for Firebase
.\gradlew.bat test                 # unit tests, when present
```

```bash
# macOS / Linux
./gradlew assembleDebug
```

- Use the wrapper, never a machine-wide Gradle install.
- Use JDK 17 (Android Studio's bundled JBR is fine). JDK 26 is too new for this toolchain.
- Android Studio creates `local.properties` automatically. Never commit it.
- A build without an Android SDK cannot succeed. If the SDK is missing, say so plainly instead of
  reporting a pass.
- Prefer `assembleDebug` before every phase report. If it cannot run, state exactly what is missing.

## 8. Data model and security rules

Follow the tree in `PLAN.md` section 3. Rules requirements:

- `/users/{uid}` — readable by signed-in users, writable only by the owner.
- `/rooms/{code}` — readable/writable only by members; the owner alone can end the trip.
- `/locations/{code}/{uid}` — readable by room members, writable only by that same `uid` while a
  member of that room.
- Joining happens through a minimal `/joinCodes/{code}` node (name + status only), readable by any
  signed-in user, so a non-member can resolve a code without reading locations, messages, or
  member details.
- Rules must be tested for **allowed and denied** access in the Rules Playground, including
  nested paths. Paste the final rules JSON in the phase report for the user to install.
- Never weaken a rule just to make a client read work; fix the data shape instead.
- Room codes: 6 characters from an unambiguous alphabet (no `0/O/1/I`), non-sequential. From
  Phase 2A, new codes are three random words from a 2,048-word list; old codes stay valid.
- `/userRooms/{uid}` (Phase 2A) is readable and writable only by that `uid`.

## 9. Location, battery, and cost rules

- Moving: write about every 10 s. Still: about every 60 s. Skip writes under ~10 m movement.
- Store `lat, lng, accuracy, speed, bearing, battery, ts` at `/locations/{code}/{uid}`.
- Enable Realtime Database offline persistence; writes resume automatically after signal loss.
- Show "last seen X ago" from `ts`; never imply a stale pin is live.
- A single "Stop sharing" toggle updates `members/{uid}/sharing` and stops the service.
- End trip stops the service and deletes room + location data.
- Voice: max 15 s, mono, 16–24 kbps, each base64 message well under 100 KB, delete older than 1 h.
- Keep thresholds in a single constants file so they can be tuned and re-audited.

## 10. Map and navigation rules

- Keep the MapLibre style URL in **one constant**:
  `https://tiles.openfreemap.org/styles/liberty`.
- Wrap the map in a `TripMap` composable so the provider can be swapped in one place.
- Show OSM/OpenFreeMap attribution; never remove it.
- If tiles fail, keep the last view and still draw pins on a plain background.
- Place search only on explicit submit (never search-as-you-type), one request at a time,
  1 request/second max, with a descriptive `User-Agent`; try `Geocoder` first; fail visibly
  when offline.
- Navigation must use the Google Maps app intent, not a routing API.

## 11. Code conventions

- Kotlin, Compose, Material 3. Prefer small composables and unidirectional state flow.
- `ViewModel` + `StateFlow` for screen state; repositories expose `Flow`/callbacks and hide
  Firebase types from the UI layer.
- Manual dependency injection is fine. Add Hilt only if it clearly reduces complexity, and ask
  first.
- No unnecessary libraries. Every dependency must earn its place and be recorded in
  `gradle/libs.versions.toml`.
- No `!!` as a shortcut, no `GlobalScope`, no blocking calls on the main thread.
- Comment Android quirks and *why* decisions were made; do not narrate obvious code.
- Never log tokens, full locations, or personal data. Errors get context, not payload dumps.
- Keep UI text in `strings.xml` when it will be reused; short one-off labels may be inline.
- Preserve the existing visual language: one teal accent, paper-like background, system fonts,
  no gradients, no decorative animation, no emoji in UI.
- Provide empty, loading, error, and success states for every new flow. Silent failure is a bug,
  especially for missing transcripts, denied permissions, offline mode, and failed database reads.

## 12. Definition of done (per phase)

A phase is complete only when all are true:

- The phase's items in `PROMPT.md` are met one by one.
- `assembleDebug` succeeds (or the report states exactly which user-owned prerequisite prevented
  it).
- New security rules are tested for allowed and denied access.
- Every new screen has loading, empty, error, and success states where applicable.
- No secret, real location data, or `google-services.json` is committed.
- The README is updated if setup, commands, or structure changed.
- A short report is posted: what was built, how to test on a real phone, manual steps, known
  risks. End by asking for approval.

## 13. Phase gates

| Phase | Focus | Gate before moving on |
| --- | --- | --- |
| 0 | Environment, Firebase project, `google-services.json` | Project opens and builds |
| 1 | Compose skeleton, navigation, Google sign-in, profile | Login and sign-out on a real phone |
| 2 | Rooms, 6-character codes, members, end trip, rules | Two accounts share one room; rules deny outsiders |
| 2A | Paste, editable name, recent trips, word codes, share, join link, QR | Join by paste, link and QR on two phones; name and recent trips survive reinstall |
| 3 | Live map, foreground location, permission flow | Pin updates with the screen locked |
| 3A | Sharing status and Stop button | Status correct while browsing other trips |
| 3B | Offline area, latest-position uploads, offline status, SMS | Map and positions usable in airplane mode |
| 3C | Satellite switch, open in Google Maps | Both views work |
| 4 | Shared destination, search, navigation intent | Destination syncs; Google Maps opens |
| 5 | Regroup, far-behind, stale-position, SOS, arrived | Alerts arrive with the screen locked |
| 6 | Chat and push-to-talk clips | Voice records, plays, and expires on both phones |
| 7 | Polish, dark mode, privacy screen, signed APK | Clean install on a fresh phone |
| 8 | Optional live walkie-talkie (WebRTC) | Only if Phase 6 is insufficient |

Do not skip a gate because the next phase "depends on it".

## 14. Stop and ask

Escalate to the user before:

- Changing the package name, application ID, or min/target/compile SDK.
- Adding a paid service, enabling Firebase billing, or enabling any Google Cloud API.
- Swapping the map tile provider, geocoder, or adding a routing/voice SDK.
- Changing the Realtime Database schema, the join mechanism, or the security-rule model.
- Adding a new permission beyond location, background location, and notifications.
- Adding an architectural dependency (WebRTC stack, DI framework, media library).
- Editing `PROMPT.md` (the answer is no), or `PLAN.md` for anything but a requested improvement.

Already approved for Phase 2A: the `/userRooms` node, word codes, Firebase Hosting (static join
page only) and ZXing `core`.

Already approved for Phases 3B and 3C: OpenFreeMap offline downloads within its limits, SMS through
the phone's SMS app (never `SEND_SMS`), and EOX Sentinel-2 satellite tiles. Phase 3D is a
user-approved exception to constraint 2: Maps SDK for Android
with the user's key from `local.properties`, billing on a project separate from Firebase. No other
Google Maps API.

## 15. Manual steps owned by the user

An agent cannot do these. Ask for them instead of guessing:

- Installing Android Studio / the Android SDK and creating a device or enabling USB debugging.
- Creating the Firebase project on Spark, adding the Android app
  `com.vjashwin.tripsync`, and adding the debug/release SHA-1.
- Enabling Google sign-in and creating the Realtime Database.
- Downloading `google-services.json` into `app/` and pasting security rules into the console.
- Testing multi-user behaviour on two real phones (background location, OEM battery killers,
  voice playback).
- Creating and backing up the release keystore in Phase 7.
