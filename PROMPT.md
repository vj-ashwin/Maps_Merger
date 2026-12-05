# OpenCode Prompt: TripSync

How to use this file:
1. Put `PLAN.md` and `PROMPT.md` in the root of an empty Android project folder (or let OpenCode create the project).
2. Paste **Section A (Master prompt)** once at the start of the session.
3. Then paste **one phase prompt at a time** from Section B. Test on a real phone before moving to the next phase.
4. Use Section C when something breaks.

---

## Section A: Master prompt (paste first)

```
You are a senior Android engineer helping me build "TripSync", an app for a group of 3-5 friends travelling together. Read PLAN.md in this repo fully before doing anything. It is the source of truth for scope, architecture, data model and security rules.

HARD CONSTRAINTS
- Native Android, Kotlin, Jetpack Compose, Material 3, MVVM with ViewModel + StateFlow. minSdk 26, targetSdk latest stable.
- 100% free with NO credit card and NO Google Cloud billing. Firebase Spark plan only. Use Firebase Authentication (Google sign-in via Credential Manager) and Firebase Realtime Database.
- Do NOT use: Google Maps SDK / maps-compose / any Google Maps API key, Firestore for locations, Firebase Storage, Cloud Functions, FCM server push, Google Directions/Routes/Places APIs, or any paid or key-requiring service.
- Map: MapLibre Native for Android (org.maplibre) with the OpenFreeMap style https://tiles.openfreemap.org/styles/liberty (no key). Wrap it in a composable (e.g. TripMap) and keep the style URL in one constant. Show OSM/OpenFreeMap attribution.
- Place search: Nominatim public API, only on explicit submit (never search-as-you-type), max 1 request per second, with a descriptive User-Agent. Fall back to Android Geocoder. Handle failures offline.
- Navigation to the destination = open the Google Maps app with a navigation intent. Do not call any routing API.
- Background tracking must use a foreground service with foregroundServiceType="location", a persistent notification, and correct permission flow for Android 10-15 (foreground location, then background location, then POST_NOTIFICATIONS).
- Secrets: never hardcode anything sensitive. google-services.json is provided by me; do not invent it.
- Write location updates efficiently: ~10 s when moving, ~60 s when still, skip if moved < 10 m. Enable RTDB offline persistence.

HOW TO WORK
- Work phase by phase. When I give you a phase, do ONLY that phase.
- Before coding a phase, give me a short plan (files you will create/change). Then implement.
- Keep code simple, readable and commented where Android quirks matter. No unnecessary libraries. Use Hilt only if it clearly helps; manual dependency injection is fine.
- After each phase: make sure the project builds (./gradlew assembleDebug), then tell me (1) what you built, (2) exactly how to test it on my phone, (3) any manual step I must do (Firebase console, permissions, etc.).
- If something needs a value only I can provide (package name, API key, SHA-1), stop and ask. Do not guess.
- Never expand scope beyond PLAN.md without asking.
- Create an AGENTS.md in the repo root summarising these constraints and the project structure so future sessions stay consistent.

Confirm you have read PLAN.md by summarising the architecture in 8 lines, then wait for my first phase.
```

---

## Section B: Phase prompts (paste one at a time)

### Phase 1: Skeleton and login
```
Phase 1. Create the Android project skeleton (package: <YOUR_PACKAGE_NAME>) with Compose, Material 3 and a simple navigation graph (Login, Home, Room). Add Firebase Auth with Google sign-in using Credential Manager. After login, save a user profile at /users/{uid} (name, photoUrl, and a colour picked from a fixed palette of 8 distinct colours). Add sign-out. Add a .gitignore that excludes local.properties and keystores. Tell me where to put google-services.json and what to enable in the Firebase console.
```

### Phase 2: Rooms
```
Phase 2. Implement rooms per PLAN.md: create a room (6-character code from an unambiguous alphabet, no 0/O/1/I), join by code, member list with colours, leave room, and owner-only "End trip" which deletes the room and its location data. Solve the "join before being a member" problem from PLAN.md safely (for example a /joinCodes/{code} node), then update the database security rules and give me the final rules JSON to paste into the Firebase console. Include a rules self-check list I can run in the Rules Playground.
```

### Phase 3: Live map and background location
```
Phase 3. Add the Map screen using MapLibre Native for Android with the OpenFreeMap liberty style (wrapped in a TripMap composable; no API key). Implement LocationForegroundService using FusedLocationProviderClient that writes my position to /locations/{code}/{uid} with the throttling rules from the master prompt, including battery level and timestamp. Implement the complete permission flow with clear explanation screens (foreground, then background, then notifications) and a screen that guides the user to disable battery optimisation for this app. Show every member as a coloured marker with name and "last seen X ago", and a button to fit the camera to everyone. Add a "Stop sharing" toggle that updates members/{uid}/sharing and stops the service. Make sure sharing continues with the screen locked.
```

### Phase 4: Destination and navigation
```
Phase 4. Add a shared destination: any member can set it by long-pressing the map or by typing a place name and pressing search (use Nominatim with a User-Agent header, one request at a time, 1 request/second max, with Android's Geocoder as fallback and graceful failure when offline). Store it at /rooms/{code}/destination and show it as a flag marker for everyone, with a bottom card showing destination name, straight-line distance from me, and a "Navigate" button that opens the Google Maps app via the google.navigation intent (fallback to a geo: intent). Show a small list of members with their straight-line distance to the destination, sorted by closest, and mark members as "Arrived" when within 100 m. Post a local notification to everyone when the destination changes.
```

### Phase 5: Safety and sync
```
Phase 5. Add: (1) a "Regroup here" action that drops a regroup pin at /rooms/{code}/regroup and notifies everyone; (2) a "far behind" alert when a member is more than 1 km from the nearest other member for over 2 minutes, notifying the group; (3) a "no signal" alert when a member's last update is older than 5 minutes; (4) an SOS button (confirm dialog, then a high-priority notification to everyone with the sender's position and a button to open it on the map). Run the listeners inside LocationForegroundService so alerts work with the screen locked. Make thresholds constants in one file. Avoid duplicate notifications for the same event.
```

### Phase 6: Chat and push-to-talk clips
```
Phase 6. Add a chat bottom sheet with text messages at /rooms/{code}/messages. Add a large hold-to-talk button: record up to 15 seconds with MediaRecorder (AAC or Opus, low bitrate such as 16-24 kbps, mono), store the clip as base64 in the message (keep each message well under 100 KB), and show a play button per voice message with duration. Add an optional "auto-play incoming voice" setting. Request RECORD_AUDIO only when first needed. Delete voice messages older than 1 hour from the client side (any member's app may clean up). Handle audio focus properly and release MediaRecorder/MediaPlayer correctly.
```

### Phase 7: Polish and release
```
Phase 7. Polish: dark mode, empty/loading/error states, a first-run "what we share and why" privacy screen, an in-app trip summary when the trip ends, and cleanup of all room data on End trip. Review the whole app for battery use and unnecessary database traffic and fix problems. Then set up a signed release build: tell me how to create and back up a keystore, configure signing without committing secrets, and produce the release APK with ./gradlew assembleRelease. List the SHA-1 I must add to Firebase for the release build.
```

### Phase 8 (optional): Live walkie-talkie
```
Phase 8. Only after everything above works. Propose, with trade-offs, two free ways to add live push-to-talk (a WebRTC mesh using Realtime Database for signalling, versus a hosted free tier such as LiveKit). Recommend one for a group of up to 5 on mobile data, explain any limits I must verify, and wait for my approval before implementing.
```

---

## Section C: Debugging prompts

**Build fails**
```
The build fails. Here is the full error output:
<paste output>
Find the root cause first, explain it in two sentences, then fix it with the smallest change. Do not refactor unrelated code.
```

**Location stops when the screen locks**
```
On my <PHONE MODEL / ANDROID VERSION>, location sharing stops after the screen locks for a few minutes. Audit the foreground service, manifest permissions and foregroundServiceType, wake behaviour, and battery-optimisation handling. List the likely causes in order, fix what is in our control, and write the in-app instructions for the parts that are not (OEM battery settings).
```

**Database rules problem**
```
Firebase returns PERMISSION_DENIED when <action>. Here is the current rules JSON and the path being accessed. Explain exactly which rule blocks it, propose the minimal fix that does not weaken security for non-members, and give me three Rules Playground tests (one allowed, two denied) to verify it.
```

**Quota or battery check**
```
Review the app against the free-tier budget in PLAN.md. Estimate database writes, downloaded bytes and battery cost for 5 people on an 8-hour trip, point out anything wasteful, and fix it.
```

---

## Before you start (you must do these)

- Choose your package name (e.g. `com.yourname.tripsync`) and replace `<YOUR_PACKAGE_NAME>` in the Phase 1 prompt.
- Complete the setup checklist in `PLAN.md` section 7 (Firebase project on the free Spark plan, SHA-1, `google-services.json`). There is no Maps key and no billing step.
- Test every phase on a real Android phone, with a second phone for the multi-user phases.
