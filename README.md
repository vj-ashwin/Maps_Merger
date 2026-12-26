# TripSync

**One shared map for a group trip — live location, one destination, push-to-talk.**

TripSync is a native Android app for small groups (3–5 friends) travelling together. Everyone
joins one room with a 6-character code, sees everyone else on a single map, shares one
destination, and stays in touch with text chat and short push-to-talk clips.

It is designed to cost **₹0**: no Google Cloud billing account, no credit card, no paid map SDK,
no server, and no Play Store fee. The APK is shared directly.

> **Repository naming:** the GitHub repository is `vj-ashwin/Maps_Merger`; the product inside it is
> **TripSync**. The plan lives in [`PLAN.md`](./PLAN.md), the phased build prompts in
> [`PROMPT.md`](./PROMPT.md), and agent rules in [`AGENTS.md`](./AGENTS.md).

---

## Status

| Item | State |
| --- | --- |
| Phase 0 — environment | Complete: Gradle project, Compose skeleton, dependency catalog, launch screen |
| Phase 1 — skeleton + login | Complete: tested on a phone and approved |
| Phase 2 — rooms | Complete: tested and approved |
| Phase 2A — easier rooms | Complete: tested and approved |
| Phase 3 — live map | Complete: tested and approved |
| Phases 3A to 3D — sharing status, weak signal, maps | Complete: tested and approved |
| Phases 4 and 4A - destination, finding places | Complete: tested and approved |
| Phase 4B - UI improvements | Complete, approved |
| Android SDK | Installed; path set in the git-ignored `local.properties` |
| Firebase project / `google-services.json` | Per machine, user-owned (not committed) |
| Build verification | `assembleDebug` passes |

The app has Google sign-in, a saved profile, sign-out, and trip rooms (create, join by code,
member list, leave, end trip), recent trips, invites by share, link or QR code, and an editable
name, and a live map with background location sharing.

---

## What it does

- **Rooms** — create a room, get a 6-character code (no `0/O/1/I`), friends join with it.
- **Live map** - every member is a coloured circle with their initial. Tap one for "last seen",
  distance and battery level. People close together share one circle with a count.
- **Shared destination** — the trip owner sets it; everyone sees the same flag and straight-line
  distance; one tap opens turn-by-turn navigation in the phone's Google Maps app.
- **Safety** — regroup pin, "someone is far behind" alert, "no signal / stale position" alert,
  SOS, and an "arrived" status within 100 m of the destination.
- **Chat and push-to-talk** — group text messages plus short hold-to-record voice clips.
- **Battery-aware tracking** — a foreground service keeps location flowing with the screen
  locked, while throttling writes when nobody is moving.

## What it deliberately is not

No iOS, no web app, no Google Maps SDK, no in-app turn-by-turn routing, no Cloud Functions,
no Firebase Storage, no FCM server push, no Play Store listing, no private one-to-one chats.
See [`PLAN.md`](./PLAN.md) section 10 for the full list.

---

## Hard constraints

These are non-negotiable and shape every technical choice:

1. **Native Android**, Kotlin + Jetpack Compose + Material 3, MVVM with `ViewModel` + `StateFlow`.
2. **Free forever** — Firebase Spark plan only. Never enable billing.
3. **No Google Maps SDK and no Maps API key.** The map is MapLibre Native with free
   OpenFreeMap tiles. Google Maps is only opened by intent for navigation.
4. **No server code** — no Cloud Functions, no Firebase Storage, no server-sent FCM.
5. **Background location must survive a locked screen** — foreground service of type
   `location` with a persistent notification, plus a full permission flow.
6. **Distribution** — signed APK shared via Drive/WhatsApp or Firebase App Distribution.

---

## Architecture

```
Android app (Kotlin, Compose, MVVM)
 ├─ Auth        Firebase Auth (Google via Credential Manager)
 ├─ Map         MapLibre Native + OpenFreeMap "liberty" style (no API key)
 ├─ UI          Login, trip list (first screen), create, trip, map with bottom sheet
 ├─ Service     LocationForegroundService
 │                ├─ FusedLocationProviderClient -> /locations/{code}/{uid}
 │                └─ room listeners -> local notifications (SOS, regroup, far behind, destination)
 ├─ Data        repositories over Firebase Realtime Database
 ├─ Voice       MediaRecorder (record) / MediaPlayer (play)
 └─ Search      Android Geocoder -> Nominatim on explicit submit (max 1 req/s)

Firebase Spark plan
 ├─ Authentication
 └─ Realtime Database (+ security rules)

On-device / external free services
 ├─ Google Maps app (navigation intent, no API)
 └─ OpenFreeMap tiles, Nominatim geocoding
```

### Why Realtime Database, not Firestore

Location updates are tiny but frequent. Firestore charges per document read/write and its free
daily quota would be exceeded in a single trip day. Realtime Database is limited by bandwidth,
which is cheap for a group of five. Full estimate in [`PLAN.md`](./PLAN.md) section 4.

### Data model

```
/users/{uid}
    name, photoUrl, color

/rooms/{code}
    name, ownerUid, status ("active" | "ended"), createdAt
    destination: { lat, lng, name, setBy, setAt }
    regroup:     { lat, lng, note, by, at }          // optional
    members/{uid}: { name, color, joinedAt, sharing }
    messages/{pushId}: { type: "text"|"voice"|"sos", uid, ts, text?, audioB64?, durMs? }

/joinCodes/{code}                                     // added in Phase 2
    name, status                                      // lets a signed-in user look up a room
                                                      // before joining, without exposing data

/locations/{code}/{uid}
    lat, lng, accuracy, speed, bearing, battery, ts

/userRooms/{uid}/{code}                               // private recent trips (Phase 2A)
    name, lastOpened
```

Security rules are written in Phase 2 and tested in the Rules Playground. Reads are restricted to
room members; writes to a location only by its owner; joining is possible without making room
content public. Draft rules and the join problem are documented in [`PLAN.md`](./PLAN.md)
section 3.

---

## Free-tier discipline

Built into the app, not left to chance:

- Update every ~10 s while moving, every ~60 s while still.
- Skip the write when the device moved less than ~10 m.
- Stop all writes when the trip ends or the user taps "Stop sharing".
- Enable Realtime Database offline persistence so positions queue and resume after signal loss.
- Voice clips are 15 s max, mono, 16–24 kbps, stored as base64 and auto-deleted after one hour.

Check the Firebase usage dashboard after the first real trip.

---

## Project structure

```
Maps_Merger/
├─ PLAN.md                     Product plan (source of truth — do not edit)
├─ PROMPT.md                   Phased build prompts (source of truth — do not edit)
├─ AGENTS.md                   Rules for AI coding agents
├─ README.md                   This file
├─ build.gradle.kts            Root build file
├─ settings.gradle.kts         Module and repository configuration
├─ gradle/libs.versions.toml   Version catalog (AGP, Kotlin, Compose, Firebase, MapLibre)
├─ gradlew / gradlew.bat       Gradle 9.6.0 wrapper
└─ app/
   ├─ build.gradle.kts         Android module config (namespace, SDK levels, dependencies)
   ├─ proguard-rules.pro
   └─ src/main/
      ├─ AndroidManifest.xml
      ├─ java/com/vjashwin/tripsync/
      │  ├─ MainActivity.kt
      │  ├─ TripSyncApp.kt     Application class, Firebase wiring
      │  ├─ data/auth/         sign-in and profile repositories
      │  ├─ data/model/        plain data classes and member colours
      │  ├─ data/rooms/        room codes and room repository
      │  └─ ui/                navigation, ViewModels, screens/, components/, theme/
      └─ res/                  strings, theme, adaptive launcher icon
```

Also in that package: `data/location/`, `service/` (location sharing), `map/` (both map providers,
shared camera and pins), `search/` and `util/`. Unit tests are in `app/src/test/`. Every screen has
light, dark and large-font previews in Android Studio, except the map itself. Keep files small and
named after what they export.

---

## Getting started

### Prerequisites

| Tool | Version |
| --- | --- |
| Android Studio | Current stable (includes the Android SDK and emulator) |
| JDK | 17 (Android Studio's bundled JBR is fine; JDK 26 is too new for this toolchain) |
| Android SDK | API 36 platform + build tools (installed by Android Studio) |
| Firebase | Spark plan (free), Realtime Database enabled |
| Phone | Android 8.0 (API 26) or newer, USB debugging enabled |

The build uses Android Gradle plugin 9.5.3 with Gradle 9.6.0.

### 1. Install and open

1. Install Android Studio.
2. **Open** this folder (`Maps_Merger`). Gradle sync downloads the toolchain defined in
   `gradle/libs.versions.toml`.
3. Accept the SDK licences when prompted. Android Studio writes `local.properties` with your SDK
   path; that file is git-ignored.

Command-line alternative (after SDK installation):

```powershell
# Windows PowerShell
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat assembleDebug
```

```bash
# macOS / Linux
./gradlew assembleDebug
```

### 2. Create the Firebase project (manual, free)

Do **not** upgrade to Blaze and do **not** create a Maps API key.

1. Create a project at <https://console.firebase.google.com> on the **Spark** plan.
2. Add an **Android** app with package name `com.vjashwin.tripsync`.
3. Add your debug SHA-1. Get it with:
   ```powershell
   .\gradlew.bat signingReport
   ```
4. Enable **Authentication -> Google**.
5. Create a **Realtime Database** in a nearby region (e.g. Singapore), start in **locked mode**.
6. Download `google-services.json` and place it at `app/google-services.json`
   (git-ignored; never commit it).
7. Paste the rules below into the Realtime Database rules editor and publish them.

Download `google-services.json` **after** steps 3–5. An earlier copy lacks the sign-in client ID
or the database URL, and the app will say which one is missing.

The `com.google.gms.google-services` plugin is applied automatically **only when**
`app/google-services.json` exists. Without it the app builds, but the login screen only reports
that Firebase is not set up.

#### Database rules (Phase 4)

Replace the whole rules editor content with this and publish it.

```json
{
  "rules": {
    "users": {
      "$uid": {
        ".read": "auth != null",
        ".write": "auth != null && auth.uid === $uid",
        ".validate": "newData.hasChildren(['name', 'color'])",
        "name": {
          ".validate": "newData.isString() && newData.val().length > 0 && newData.val().length <= 100"
        },
        "color": {
          ".validate": "newData.isString() && newData.val().matches(/^#(D32F2F|1976D2|388E3C|F57C00|7B1FA2|C2185B|5D4037|455A64)$/)"
        },
        "photoUrl": { ".validate": "newData.isString()" },
        "$other": { ".validate": false }
      }
    },
    "joinCodes": {
      "$code": {
        ".read": "auth != null",
        ".write": "auth != null && ((!data.exists() && !root.child('rooms').child($code).exists() && newData.parent().parent().child('rooms').child($code).child('ownerUid').val() === auth.uid) || (!newData.exists() && root.child('rooms').child($code).child('ownerUid').val() === auth.uid))",
        ".validate": "newData.hasChildren(['name', 'status'])",
        "name": { ".validate": "newData.isString() && newData.val().length > 0 && newData.val().length <= 60" },
        "status": { ".validate": "newData.val() === 'active'" },
        "$other": { ".validate": false }
      }
    },
    "rooms": {
      "$code": {
        ".read": "auth != null && data.child('members').child(auth.uid).exists()",
        ".write": "auth != null && ((!data.exists() && $code.matches(/^([A-HJ-NP-Z2-9]{6}|[A-Z]{3,8}-[A-Z]{3,8}-[A-Z]{3,8})$/) && newData.child('ownerUid').val() === auth.uid) || (data.child('ownerUid').val() === auth.uid && !newData.exists()))",
        ".validate": "newData.hasChildren(['name', 'ownerUid', 'status', 'createdAt'])",
        "name": { ".validate": "newData.isString() && newData.val().length > 0 && newData.val().length <= 60" },
        "ownerUid": { ".validate": "newData.val() === auth.uid" },
        "status": { ".validate": "newData.val() === 'active'" },
        "createdAt": { ".validate": "newData.isNumber()" },
        "destination": {
          ".write": "auth != null && root.child('rooms').child($code).child('ownerUid').val() === auth.uid",
          ".validate": "newData.hasChildren(['lat', 'lng', 'name', 'setBy', 'setAt'])",
          "lat": { ".validate": "newData.isNumber() && newData.val() >= -90 && newData.val() <= 90" },
          "lng": { ".validate": "newData.isNumber() && newData.val() >= -180 && newData.val() <= 180" },
          "name": { ".validate": "newData.isString() && newData.val().length > 0 && newData.val().length <= 120" },
          "setBy": { ".validate": "newData.val() === auth.uid" },
          "setAt": { ".validate": "newData.isNumber()" },
          "$other": { ".validate": false }
        },
        "members": {
          "$uid": {
            ".read": "auth != null && auth.uid === $uid",
            ".write": "auth != null && auth.uid === $uid && root.child('rooms').child($code).child('ownerUid').exists() && ((newData.exists() && root.child('joinCodes').child($code).child('status').val() === 'active') || (!newData.exists() && root.child('rooms').child($code).child('ownerUid').val() !== auth.uid))",
            ".validate": "$uid === auth.uid && newData.hasChildren(['name', 'color', 'joinedAt', 'sharing'])",
            "name": { ".validate": "newData.isString() && newData.val().length > 0 && newData.val().length <= 100" },
            "color": { ".validate": "newData.isString() && newData.val().matches(/^#(D32F2F|1976D2|388E3C|F57C00|7B1FA2|C2185B|5D4037|455A64)$/)" },
            "joinedAt": { ".validate": "newData.isNumber()" },
            "sharing": { ".validate": "newData.isBoolean()" },
            "$other": { ".validate": false }
          }
        },
        "$other": { ".validate": false }
      }
    },
    "userRooms": {
      "$uid": {
        ".read": "auth != null && auth.uid === $uid",
        ".write": "auth != null && auth.uid === $uid",
        "$code": {
          ".validate": "newData.hasChildren(['name', 'lastOpened'])",
          "name": { ".validate": "newData.isString() && newData.val().length <= 60" },
          "lastOpened": { ".validate": "newData.isNumber()" },
          "$other": { ".validate": false }
        }
      }
    },
    "locations": {
      "$code": {
        ".read": "auth != null && root.child('rooms').child($code).child('members').child(auth.uid).exists()",
        ".write": "auth != null && !newData.exists() && root.child('rooms').child($code).child('ownerUid').val() === auth.uid",
        "$uid": {
          ".write": "auth != null && auth.uid === $uid && root.child('rooms').child($code).child('members').child(auth.uid).exists()",
          ".validate": "newData.hasChildren(['lat', 'lng', 'ts'])",
          "lat": { ".validate": "newData.isNumber() && newData.val() >= -90 && newData.val() <= 90" },
          "lng": { ".validate": "newData.isNumber() && newData.val() >= -180 && newData.val() <= 180" },
          "accuracy": { ".validate": "newData.isNumber()" },
          "speed": { ".validate": "newData.isNumber()" },
          "bearing": { ".validate": "newData.isNumber()" },
          "battery": { ".validate": "newData.isNumber()" },
          "ts": { ".validate": "newData.isNumber()" },
          "$other": { ".validate": false }
        }
      }
    }
  }
}
```

Rules Playground checks (data for writes: `{"name":"Test","color":"#1976D2"}`):

| Operation | Path | Signed in as | Expected |
| --- | --- | --- | --- |
| set | `/users/alice` | `alice` | Allowed |
| get | `/users/alice` | `bob` | Allowed |
| set | `/users/alice` | `bob` | Denied |
| set | `/users/alice/name` | `bob` | Denied |
| get | `/users/alice` | signed out | Denied |
| get | `/rooms/ABC234` | `alice` | Denied |

Room checks. Create a trip in the app first, then replace `CODE` with its code and `OWNER` with
your UID (Firebase console, Authentication -> Users). `mallory` is a made-up outsider.
`MEMBER` means `{"name":"M","color":"#1976D2","joinedAt":1,"sharing":false}`.

| # | Operation | Path | Signed in as | Data | Expected |
| --- | --- | --- | --- | --- | --- |
| 1 | read | `/rooms/CODE` | `OWNER` | | Allowed |
| 2 | read | `/rooms/CODE` | `mallory` | | Denied |
| 3 | read | `/joinCodes/CODE` | `mallory` | | Allowed |
| 4 | read | `/joinCodes` | `mallory` | | Denied |
| 5 | read | `/locations/CODE` | `mallory` | | Denied |
| 6 | set | `/rooms/CODE/members/mallory` | `mallory` | `MEMBER` | Allowed (joining by code) |
| 7 | set | `/rooms/CODE/members/alice` | `mallory` | `MEMBER` | Denied |
| 8 | set | `/rooms/CODE/name` | `mallory` | `"x"` | Denied |
| 9 | set | `/joinCodes/CODE/name` | `mallory` | `"x"` | Denied |
| 10 | set | `/locations/CODE/mallory` | `mallory` | `{"lat":1}` | Denied |
| 11 | read | `/userRooms/OWNER` | `OWNER` | | Allowed |
| 12 | read | `/userRooms/OWNER` | `mallory` | | Denied |
| 13 | set | `/rooms/CODE/destination` | `OWNER` | `DEST` | Allowed |
| 14 | set | `/rooms/CODE/destination` | `mallory` | `DEST` | Denied |

`DEST` is `{"lat":13,"lng":80,"name":"x","setBy":"OWNER","setAt":1}` with your UID for `OWNER`.

#### Optional Google map

Add `MAPS_API_KEY=your-key` to the git-ignored `local.properties`; without it the switch is
hidden. The key needs Maps SDK for Android only, restricted to `com.vjashwin.tripsync` and your
SHA-1, in a Google Cloud project **separate from Firebase** (linking billing to the Firebase
project moves it off Spark).

#### Join links and QR codes (Firebase Hosting, free on Spark)

Needs [Node.js](https://nodejs.org). Run from the repository root, with your own project ID:

```powershell
npx firebase-tools login
npx firebase-tools deploy --only hosting --project YOUR_PROJECT_ID
```

Then check that `https://YOUR_PROJECT_ID.web.app/.well-known/assetlinks.json` opens, and
reinstall the app so Android verifies the link. The fingerprint in
`hosting/public/.well-known/assetlinks.json` belongs to one machine's debug key. Add the
SHA-256 from `signingReport` for any other build key, including the release key.

### 3. Run

```powershell
.\gradlew.bat installDebug
```

Or press **Run** in Android Studio with a phone or emulator selected. The app opens on the Google
sign-in screen.

### 4. Release APK (Phase 7)

```powershell
.\gradlew.bat assembleRelease
```

Keep the same keystore for every update or installs will not upgrade. Back it up; never commit it.

---

## Phase roadmap

| Phase | Scope | Gate |
| --- | --- | --- |
| 0 | Environment, Firebase project, `google-services.json` | Project opens and builds |
| 1 | Compose skeleton, navigation, Google sign-in, profile | Login works on a real phone |
| 2 | Rooms: create, join, members, leave, end trip, rules | Two accounts share one room |
| 3 | Live map, foreground location service, permission flow | Pin updates with the screen locked |
| 4 | Shared destination, search, navigation intent | Destination syncs and opens Google Maps |
| 5 | Regroup, far-behind, stale-position, SOS, arrived | Alerts arrive on a locked phone |
| 6 | Chat and push-to-talk clips | Voice plays on the other phone and expires |
| 7 | Polish, dark mode, privacy screen, signed APK | Clean install on a fresh phone |
| 8 | Optional live walkie-talkie (WebRTC) | Only if Phase 6 is not enough |

Work stops after each phase until the user approves it. See [`AGENTS.md`](./AGENTS.md).

---

## Testing checklist

- [ ] Two phones, two Google accounts, same room: pins move in real time.
- [ ] Lock the screen and walk for 10 minutes: the pin keeps updating.
- [ ] Kill the app from recents: service behaviour is understood and documented.
- [ ] Airplane mode for 2 minutes, then off: positions resume.
- [ ] Set a destination on one phone: it appears on the other within seconds.
- [ ] SOS, regroup, and far-behind alerts notify the other phone with the screen locked.
- [ ] A signed-in user who is not a member cannot read room data (Rules Playground).
- [ ] Voice clip records, uploads, plays, and disappears after one hour.
- [ ] Check Firebase usage after a full-day trip.

---

## Troubleshooting

| Symptom | Cause / fix |
| --- | --- |
| `SDK location not found` | Install Android Studio / the Android SDK, or add `sdk.dir=...` to `local.properties`. |
| Gradle fails on Java 26 | Point `JAVA_HOME` at JDK 17 or use Android Studio's bundled JBR. |
| Firebase not initialised at runtime | `app/google-services.json` is missing or the package name does not match `com.vjashwin.tripsync`. |
| `PERMISSION_DENIED` from the database | The Phase 2 rules block the path; use the prompt in `PROMPT.md` section C to debug and add allowed/denied tests. |
| Location stops when the screen locks | Foreground service, `foregroundServiceType="location"`, battery-optimisation exemption, and OEM-specific settings. See Phase 3. |
| Map is blank | OpenFreeMap tiles unreachable; keep the last view and show pins on a plain background. The style URL lives in one constant so the provider can be swapped. |

---

## Documentation

- [`PLAN.md`](./PLAN.md) — goals, decisions, architecture, data model, budget, risks, manual setup.
- [`PROMPT.md`](./PROMPT.md) — master prompt, per-phase prompts, debugging prompts.
- [`AGENTS.md`](./AGENTS.md) — operating rules and conventions for AI coding agents.

`PLAN.md` and `PROMPT.md` are the source of truth and are never edited by an agent.
