# TripSync: Project Plan

An Android app for small groups (3–5 people) travelling together. Everyone sees everyone live on one map, shares one destination, and talks over push-to-talk, all inside one app. Built to cost ₹0.

---

## 1. Goals and constraints

**Goals**
- One shared room per trip, joined with a 6-character code.
- Google login.
- Live map with every member's pin, name, colour, and "last seen".
- One shared destination that anyone can set; one tap opens turn-by-turn navigation.
- Regroup pin, "who is far behind" alert, SOS.
- Push-to-talk voice messages, plus group text chat.

**Constraints**
- Android only (classmates all use Android).
- 100% free, **no credit card anywhere**: no Google Cloud billing account, no paid cloud services, no Google Play fee (install via APK).
- No server code. No Cloud Functions, no Firebase Storage (both need the paid Blaze plan).
- Must keep working when the screen is locked and the app is in the background.

---

## 2. Key decisions (and why)

| Decision | Choice | Reason |
|---|---|---|
| App type | Native Android, Kotlin + Jetpack Compose | Only native gives reliable background location through a foreground service. A web app stops tracking when the screen locks. |
| Login | Firebase Authentication, Google provider (Credential Manager API) | Free, and it is what you asked for. |
| Map display | **MapLibre Native for Android** + **OpenFreeMap** tiles (OpenStreetMap data) | Free, open source, no API key, no account, no card. OpenFreeMap's public instance states it has no limits on map views or requests. Google Maps is dropped because its SDK needs a billing account. |
| Place search | Nominatim (OpenStreetMap's free geocoder), searched on submit, max 1 request/second, with a proper User-Agent | OpenFreeMap does not provide search. Nominatim's public server is fine for a small private group, but its usage policy forbids heavy use. Android's built-in `Geocoder` is the fallback. |
| Navigation | Launch the phone's Google Maps app with a navigation intent (`google.navigation:q=lat,lng`), falling back to a generic `geo:` intent | Free and unlimited. This uses the app already on the phone, not the Google Maps API, so no key or billing is involved. |
| Live data | **Firebase Realtime Database** (not Firestore) | Location updates are tiny and frequent. Firestore's free daily read/write caps would be exceeded in one trip day (see budget below). Realtime Database is limited by bandwidth, not per-operation counts. |
| Notifications | Local notifications from a listener inside the foreground service | FCM push needs a server to send. The service already stays alive for location sharing, so it can listen and notify locally. |
| Voice (v1) | Short push-to-talk clips, compressed (Opus/AAC, ~10–15 s), stored as base64 in Realtime Database, auto-deleted | Firebase Storage needs a paid plan. Small clips are tiny. |
| Voice (v2, optional) | Live push-to-talk with WebRTC (LiveKit or similar free tier) | Only after everything else works. |
| Distribution | Signed APK shared by Drive/WhatsApp, or Firebase App Distribution | Google Play needs a one-time fee. |

**Why not Google Maps in the app:** the Maps SDK for Android needs a billing-enabled Google Cloud project (a card on file). To keep this truly free for you and your classmates, the map is drawn with MapLibre + OpenFreeMap instead. Everything else (Google login, navigation via the Google Maps app) still works without a card.

**Tile provider risk:** OpenFreeMap is donation-funded, so there is no guarantee it stays up forever. The map code sits behind one wrapper (`TripMap`) and the tile source is a single style URL, so switching to another free provider later is a one-line change.

---

## 3. Architecture

```
Android app (Kotlin, Compose, MVVM)
 ├─ Auth: Firebase Auth (Google)
 ├─ Map: MapLibre Native, style https://tiles.openfreemap.org/styles/liberty
 ├─ UI: Home, Create/Join room, Map screen, Chat/voice sheet, Settings
 ├─ LocationForegroundService
 │    ├─ FusedLocationProvider -> writes own location to RTDB
 │    └─ Listeners on room data -> local notifications (SOS, regroup, far-behind, destination changed)
 ├─ Data layer: repositories wrapping Firebase RTDB
 └─ Voice: MediaRecorder (record) / MediaPlayer (play)

Firebase (Spark / free plan)
 ├─ Authentication
 └─ Realtime Database (+ security rules)

Google Maps app on the phone: opened by intent for turn-by-turn navigation
Nominatim (OSM): optional place-name search, one request per submit
```

### Realtime Database structure

```
/users/{uid}
    name, photoUrl, color

/rooms/{code}
    name, ownerUid, status ("active" | "ended"), createdAt
    destination: { lat, lng, name, setBy, setAt }
    regroup:     { lat, lng, note, by, at }        // optional
    members/{uid}: { name, color, joinedAt, sharing }
    messages/{pushId}: { type: "text"|"voice"|"sos", uid, ts, text?, audioB64?, durMs? }

/locations/{code}/{uid}
    lat, lng, accuracy, speed, bearing, battery, ts

/joinCodes/{code}                 // Phase 2
    name, status

/userRooms/{uid}/{code}           // Phase 2A; readable and writable only by that uid
    name, lastOpened
```

### Security rules (starting point; OpenCode should refine and test)

```json
{
  "rules": {
    "users": {
      "$uid": { ".read": "auth != null", ".write": "auth.uid === $uid" }
    },
    "rooms": {
      "$code": {
        ".read": "auth != null && data.child('members').child(auth.uid).exists()",
        ".write": "auth != null && (!data.exists() || data.child('members').child(auth.uid).exists())",
        "members": {
          "$uid": { ".write": "auth != null && auth.uid === $uid" }
        }
      }
    },
    "locations": {
      "$code": {
        ".read": "auth != null && root.child('rooms').child($code).child('members').child(auth.uid).exists()",
        "$uid": {
          ".write": "auth != null && auth.uid === $uid && root.child('rooms').child($code).child('members').child(auth.uid).exists()"
        }
      }
    }
  }
}
```

Note: joining a room means the app must be able to read the room before being a member. OpenCode must solve this (for example a small `/joinCodes/{code}` node readable by any signed-in user that holds only the room name and status) without exposing locations or messages.

---

## 4. Free-tier budget (why Realtime Database)

Assume 5 people, 8 hours moving, one location update every 10 s:

- Updates per person per day: 8 h × 360 = 2,880
- Total writes across the group: 14,400/day
- Each write is delivered to the 4 other listeners: ~57,600 reads/day

Firestore's free tier is roughly 20,000 writes and 50,000 reads per day (verify current numbers), so one trip day would exceed it. Realtime Database counts data transferred instead: each update is ~100 bytes, so the whole group uses about 6 MB/day against a multi-GB monthly allowance (verify current numbers on the Firebase pricing page).

**Battery and bandwidth rules built into the app**
- Moving: update every ~10 s. Standing still: every 60 s.
- Skip the write if the person moved less than ~10 m since the last one.
- Stop everything when the trip is ended or the person taps "Stop sharing".

---

## 5. Features by phase

**Phase 0: Setup (you do this by hand, see section 7)**
Firebase project, Android app registration, `google-services.json`. No map key needed.

**Phase 1: Skeleton + login**
Compose project, navigation, Google sign-in, profile (name, colour).

**Phase 2: Rooms**
Create room (generates 6-character code), join by code, member list, leave room, owner can end trip.

**Phase 2A: Easier rooms (improvements to Phases 1 and 2)**
Starts after Phase 2 is approved and committed. Built in this order:

1. **Paste button** for the trip code. It reads the clipboard only when tapped and accepts only a complete, valid code (spaces at either end ignored). Anything else is rejected with a message and the field is left unchanged. Typing or long-press pasting must not silently cut longer text into a wrong code.
2. **Editable name.** The Google name is the default and can be changed from Home. Later launches must not overwrite it. The new name also updates the member entry in the current trip. Maximum 30 characters.
3. **Recent trips.** Up to 5, with one active at a time. Switching does not leave the other trips. Saved on the phone and in `/userRooms/{uid}` so the list survives reinstalling (free on Spark). Ended trips are removed from the list. A trip can be reopened as often as wanted until its owner ends it.
4. **Word codes** such as `MANGO-TIGER-RIVER`: three words from a bundled list of 2,048, used for new trips instead of 6 characters. Existing 6-character codes keep working. The paste check and database rules accept both formats.
5. **Share button** using the Android share sheet (WhatsApp, SMS, email). No new permissions.
6. **Tap-to-join link**, `https://<project>.web.app/join/<code>`, served as static files by Firebase Hosting on the free Spark plan and verified as an Android App Link. It opens the app and asks before joining. Without the app, the page shows the code. No server code.
7. **QR code** of the join link, shown in the app and scanned with the phone's normal camera. Uses ZXing `core` to draw it; no scanner or camera permission in the app.
8. **Pull down to refresh** on the trip screen, which fetches the current data from the server.

9. **Screen flow:** Home (name, "Trip room") -> trip list, with a separate "Create trip" button and join by code -> create screen or the trip room. Creating a trip opens it. Back goes from the room or create screen to the list, then to Home. This replaces the "Switch trip" button.
10. **Refresh fix:** pull to refresh always finishes and says when the data is up to date.

When Phase 3 is built, location is shared with the active trip only (the last one opened).

**Phase 2AA: Offline refresh**
Pull to refresh without an internet connection says "No internet connection". "Up to date" is shown only after data was really fetched from the server.

**Phase 3: Live map**
Foreground location service, MapLibre map with OpenFreeMap tiles, runtime permission flow (foreground, then background, then notifications), live pins with name/colour/"last seen", camera that fits everyone.

**Phase 3A: Sharing status**
- The trip list marks the trip that is receiving your location.
- The list and the trip screen show "Sharing with <trip> · Stop".
- Opening or browsing another trip no longer stops sharing. Sharing moves only when it is turned on in another trip (replaces "the last one opened").

**Phase 3B: Weak internet**
1. Download the trip area for offline use, started by the user. Each download stays within OpenFreeMap's limits: 3,000 tiles, 50 MB, 4 parallel requests, app-specific User-Agent.
2. Send only the latest position after signal returns, not every queued one.
3. Keep friends' last positions visible offline, with their age.
4. Show offline status, such as "No signal, showing positions from 12 min ago". The map screen never loads endlessly.
5. "Send my location by SMS" opens the SMS app with coordinates filled in. The user presses send every time. No SMS permission and no automatic sending.

**Phase 3C: Satellite view**
- Map / Satellite switch. Satellite uses EOX Sentinel-2 cloudless (no key; about 10 m per pixel; non-commercial licence; attribution shown). The normal map stays the default and is the one downloaded for offline use. Esri imagery is left out because its terms expect an account and key.
- "Open in Google Maps" for a friend's position, using an intent.

**Phase 3D: Google map view (trial, on branch `phase-3d-google-maps`)**
An optional "Google map" switch on the map screen showing the same pins, with Google's satellite view. The free map stays the default and is the only one saved for offline use. Uses the user's own key from `local.properties` (`MAPS_API_KEY`), in a Google Cloud project separate from Firebase so Firebase stays on Spark. Only Maps SDK for Android; no map ID. Tested, approved and merged into `main`.

**Phase 4: Destination + navigation**
Improvement (replaces "anyone can set it" for the destination): only the trip owner selects or changes the destination, by long-pressing the map or searching a place name. Everyone sees it, and an "Open in Google Maps" button opens the current destination in the phone's Google Maps app through an intent, with no API key. If the owner changes it, the next tap opens the new one; a route already open in Google Maps does not change by itself. Database rules let only the owner write it.
Set destination by long-press on the map or by searching a place name (Nominatim, submit-to-search, 1 request/second max, identifying User-Agent; Android `Geocoder` as fallback). Show distance/ETA as straight-line distance to start. "Navigate" button opens Google Maps.

**Phase 4A: Find places with Google Maps, free**
- "Find in Google Maps" opens the Google Maps app; the owner copies the coordinates and uses "Paste location" in TripSync, then names and saves the destination.
- The phone's built-in `Geocoder` is tried first for search, with Nominatim as the fallback (reverses the earlier order).
- No Places API and no key.

**Phase 4B: UI improvements**
Done with Claude Opus 5.6, before Phase 5. Scope to be agreed with the user first. Visual changes only: no new features or database changes.

**Phase 5: Safety and sync**
Regroup pin, "X is far from the group" alert (e.g. over 1 km from the nearest other member), "X hasn't updated in 5 min" alert, SOS button, "arrived" status when within 100 m of the destination.

**Phase 6: Chat and push-to-talk clips**
Text chat. Hold-to-record voice clip (max 15 s), upload to the room, auto-play option, delete clips older than 1 hour.

**Phase 7: Polish**
Battery-optimisation guidance screen, dark mode, empty/error states, trip history cleanup, signed release APK.

**Phase 8 (optional): Live walkie-talkie**
WebRTC push-to-talk. Only if Phase 6 isn't enough.

---

## 6. Risks and how to handle them

| Risk | Handling |
|---|---|
| Phones from Xiaomi, Oppo, Vivo, Realme, Samsung kill background apps | Foreground service with a persistent notification, request "ignore battery optimisation", and add an in-app guide screen. Test on your classmates' real phones. |
| Android 14+ foreground service type rules | Declare `foregroundServiceType="location"` and the matching permissions in the manifest. |
| Android 10+ background location permission is a separate step | Ask in order: foreground location, then background location, then notifications (Android 13+). Explain why before each. |
| Database abuse by someone who guesses a room code | Rules restrict reads to members. Use 6-character codes from a non-guessable alphabet. Owner can end the trip. |
| Poor mobile signal on a trip | Cache last-known positions locally and show "last seen X min ago". Writes resume automatically (RTDB offline persistence on). |
| Public free map or geocoding server is slow or goes down | Cache the last map view, show pins on a plain background if tiles fail, and keep the style URL in one constant. Nominatim is only used on explicit search. |
| Free quota surprise | Add the update throttling above. Check the Firebase usage dashboard after the first real trip. |
| Privacy | Location is visible only inside the room, only while sharing is on. "Stop sharing" is one tap. Data is deleted when the trip ends. Tell classmates what is shared. |

---

## 7. Manual setup checklist (you do this; OpenCode cannot)

1. Install Android Studio, create an emulator or enable USB debugging on your phone.
2. Create a Firebase project on the free **Spark** plan. Do not upgrade to Blaze.
3. In Firebase: add an Android app with your package name (e.g. `com.yourname.tripsync`).
4. Add your debug **SHA-1** (and later your release SHA-1) in Firebase project settings. Get it with `./gradlew signingReport`.
5. Enable **Authentication → Google** sign-in.
6. Create a **Realtime Database** (choose a region near India, e.g. Singapore), start in locked mode, then paste the rules from `PLAN.md`.
7. Download `google-services.json` and place it in `app/`.
8. Do **not** enable billing, and do **not** create any Google Maps API key. The map needs no key.
9. Add `local.properties`, `google-services.json` and your keystore to `.gitignore` if the repo is public.
10. Phase 2A, tap-to-join link: set up **Firebase Hosting** (free on Spark), add the debug **SHA-256** (and later the release one) to the link verification file, and deploy the page.

---

## 8. Testing checklist

- [ ] Two phones, two Google accounts, same room: pins move in real time.
- [ ] Lock the screen and walk around for 10 minutes: pin still updates.
- [ ] Kill the app from recents: service behaviour is understood and documented.
- [ ] Turn on airplane mode for 2 minutes, then off: positions resume.
- [ ] Set destination on one phone: appears on the other within seconds.
- [ ] SOS, regroup, and far-behind alerts trigger notifications on the other phone.
- [ ] A user who is not in the room cannot read its data (test rules in the Firebase console simulator).
- [ ] Voice clip records, uploads, plays on the other phone, and expires.
- [ ] Check Firebase usage after a full-day trip.

---

## 9. Distribution

Build a signed release APK (`./gradlew assembleRelease`), share through Drive or WhatsApp, and have classmates allow "install unknown apps". Keep the same keystore for every update, or installs will not upgrade. Back it up.

---

## 10. Things deliberately left out (to stay free and simple)

Google Maps SDK and any Google Cloud billing, Cloud Functions, Firebase Storage, FCM server push, paid Directions/Routes APIs, in-app turn-by-turn routing, Google Play listing, iOS, user-to-user private chats, trip history across months. (The Phase 2A list of up to 5 recent trips only reopens trips that are still active; it keeps no history of ended ones.)

---

## 11. Improvement log

Every improvement requested by the user is recorded here and in its phase in section 5.

| Phase | Improvement | Status |
|---|---|---|
| 2A | Paste button, editable name, recent trips, word codes, share button, tap-to-join link, QR code, pull to refresh, screen flow, refresh fix | Done |
| 2AA | Offline message on pull to refresh | Done |
| 3A | Sharing status and Stop on list and trip screens; browsing keeps sharing on | Done |
| 3B | Offline area download, latest position only, cached positions, offline status, SMS by hand | Done |
| 3C | Satellite switch, "Open in Google Maps" | Done |
| 3D | Optional Google map view | Done |
| 4 | Only the owner sets the destination; everyone opens it in Google Maps | Built, awaiting test |
| 4A | Find in Google Maps and paste the location; phone search first | Planned |
| 4B | UI improvements with Claude Opus 5.6 | Planned, scope open |
