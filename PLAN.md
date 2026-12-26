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
| Place search | Android's built-in `Geocoder` first, then Nominatim (OpenStreetMap's free geocoder), searched on submit, max 1 request/second, with a proper User-Agent | OpenFreeMap does not provide search. Nominatim's public server is fine for a small private group, but its usage policy forbids heavy use. |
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

9. **Screen flow:** Home (name, "Trip room") -> trip list, with a separate "Create trip" button and join by code -> create screen or the trip room. Creating a trip opens it. Back goes from the room or create screen to the list, then to Home. This replaces the "Switch trip" button. (Phase 4B makes the trip list the first screen.)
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
Done with Claude Opus 5.6, before Phase 5. No database changes, new permissions, new libraries or paid services.

**Agreed with the user:**
- The reliability fixes (A1-A5) come first, before any visual work.
- The trip list becomes the first screen, replacing Home (C5). Name, colour and "Sign out" move to a profile menu opened from the avatar in its top bar.
- A friend's battery level is shown in the member details (B3).
- Grouping overlapping pins (B2) and tapping a member for details (B3) are included, although they are small features.

**Audit of 26 December 2026.** Covers the working tree, including the uncommitted Phase 4 and 4A code. Phase 4A arrived during the audit, so its map screen and destination card changes were re-checked, but not its place search changes.

**How this was checked.** Every screen, component, view model, map file and repository behind the UI was read. Contrast ratios were calculated. The app was not run, so items marked *(confirm on phone)* are predictions from the code. Heights in dp are estimates at the default font size.

**Paths** are relative to `app/src/main/java/com/vjashwin/tripsync/`.

#### Summary

The base is good: clear wording, real error states, unidirectional state, and Firebase kept out of the UI. The experience falls short in four places:

1. **Opening the app without signal locks the user out of their trips.** This undoes much of Phase 3B.
2. **The map gets about a third of the map screen** for a trip owner, and none of it in landscape.
3. **The app looks unfinished.** There are no top bars, icons or cards, and Material's default lavender shows through the teal theme.
4. **Reaching the map takes three taps** through mostly empty screens.

If only three things are done: fix offline launch (A1), rebuild the map screen around a bottom sheet (B1), and complete the theme and top bars (C1, C2).

| Priority | Meaning |
|---|---|
| P1 | Blocks or misleads someone on a trip |
| P2 | Clearly noticeable, affects everyday use |
| P3 | Polish |

Size: **S** = one or two files, **M** = one screen or several files, **L** = several screens.

#### All findings

| ID | Finding | Priority | Size |
|---|---|---|---|
| A1 | Offline launch locks the user out of trips | P1 | M |
| A2 | Room and map screens can be blank | P1 | S |
| A3 | An ended trip is reported as a connection problem on the map | P1 | S |
| A4 | Sharing can fail without a message | P1 | S |
| A5 | Battery settings button can crash | P1 | S |
| B1 | Controls squeeze the map | P1 | L |
| B2 | Pins overlap when friends are together | P2 | M |
| B3 | Pins and member rows do not respond to taps | P2 | M |
| B4 | The map loses its position | P2 | S |
| B5 | Map type controls are unclear | P2 | S |
| B6 | Setting a destination is hard to discover and check | P2 | M |
| C1 | Theme is incomplete | P2 | S |
| C2 | No top bars or consistent back button | P2 | M |
| C3 | Trip screen gives everything the same weight | P2 | M |
| C4 | Trip list looks like a stack of buttons | P2 | M |
| C5 | Home adds a tap and little else | P2 | M |
| C6 | Messages look alike and can be off screen | P2 | S |
| C7 | Keyboard may cover the join field | P2 | S |
| C8 | Content stretches on wide screens | P3 | S |
| C9 | Sign-in screen is bare and shows developer wording | P3 | S |
| D1 | Screen reader gaps | P2 | S |
| D2 | Member colours fail contrast in places | P2 | S |
| E1–E7 | Architecture | P2–P3 | see Architecture below |

#### A: Reliability problems the user sees

##### A1. Offline launch locks the user out of trips (P1)

`data/auth/ProfileRepository.kt` waits for a server write on every launch. Offline, that write never completes, so after 15 seconds the profile becomes an error. Home then shows only "Try again" and "Sign out". The "Trip room" button exists only when the profile is ready, so cached trips, saved maps and SMS cannot be reached.

**Fix:** save the last profile on the phone and use it immediately, then refresh it in the background. Show the error only when there has never been a profile.

**Done when:** in airplane mode, after force-stopping the app, a cached trip and its map open without a 15 second wait.

##### A2. Room and map screens can be blank (P1)

In `ui/TripSyncNavHost.kt`, both routes draw nothing unless the profile is ready. If Android restores the app on one of these screens, it is blank while the profile loads, and stays blank if loading fails.

**Fix:** show loading and error states there too. A1 makes this rare, but not impossible.

##### A3. An ended trip looks like a connection problem (P1)

`ui/MapViewModel.kt` turns both "trip is gone" and "could not read" into the same failure. Someone on the map when the owner ends the trip is told to check their connection, and "Try again" never works.

**Fix:** add an "ended" state with "That trip has ended" and a button to the trip list. `RoomViewModel` already makes this distinction.

##### A4. Sharing can fail without a message (P1)

`startSharing()` reports success once Android accepts the request. If the service then fails to start (`service/LocationForegroundService.kt`), it clears the session and the switch stays off, with no explanation. The switch also shows nothing while starting.

**Fix:** replace the nullable trip code in `LocationSharing` with explicit states: off, starting, on, failed. Show progress and the existing "Could not start sharing" message.

##### A5. Battery settings button can crash (P1)

`MapScreen.kt` and `SharingPermissionFlow.kt` open system settings without handling a missing screen. A phone without that screen would crash the app. `OpenInMaps.kt` already handles this correctly.

**Fix:** one shared helper that falls back to the app's own settings page.

#### B: Map screen

##### B1. Controls squeeze the map (P1)

Everything below the map in `ui/screens/MapScreen.kt` has a fixed height, and the map gets what is left. For an owner with a destination set:

| Block | Approx. height |
|---|---|
| Destination name, distance, three button rows (one new in 4A) | 180 dp |
| Share switch | 48 dp |
| Member list | 120 dp |
| Two rows of text buttons | 96 dp |
| Padding | 16 dp |
| **Total** | **about 460 dp** |

On an 800 dp tall phone this leaves roughly 270 dp for the map, about a third of the screen. In landscape, split screen or at large font sizes the controls need more than the whole height, so the map shrinks to nothing and the lower buttons are cut off. The member list shows about three of five people in a small nested scroll area.

Phases 5 and 6 must add SOS, regroup and voice buttons here. There is no room for them now.

**Fix:** a full-screen map with a draggable bottom sheet (Material 3 `BottomSheetScaffold`, already available).

```
┌──────────────────────────────┐
│ (←)  Goa trip        (layers)│  floating buttons
│ No signal · 12 min old       │  only when offline
│                              │
│             MAP              │
│                              │
│                    (show all)│
│ © attribution                │  always above the sheet
├──────────── ▬▬ ──────────────┤
│ Baga Beach · 4.2 km  [Go]    │  collapsed: about 150 dp
│ Sharing location        (on) │
├──────────────────────────────┤
│ Asha      1.2 km · just now  │  expanded
│ Ravi      Arrived            │
│ Meera     Not sharing        │
│ Offline map · SMS · Battery  │
└──────────────────────────────┘
```

- Collapsed: destination, "Go" and the sharing switch. These matter while moving.
- Expanded: all members, then the occasional tools with icons and labels.
- Landscape and wide windows: the same content in a side panel of about 360 dp.
- Keep both the free map's attribution and Google's logo above the sheet. Google's map needs its padding set for this.
- "Show all" must also allow for the sheet, or pins end up underneath it.

##### B2. Pins overlap when friends are together (P2)

Each pin has a two-line label up to 160 dp wide. In one car or at one café the labels cover each other, which is the normal case for this app.

**Fix:**
- Draw each person as a 32–36 dp circle in their colour with their initial, and move "last seen" to the sheet.
- Show the full label only for the selected person, or when zoomed in.
- When circles overlap, combine them into one with a count. Tapping it zooms in.
- Give your own pin a distinct ring.
- For stale pins, use a grey ring and a small clock as well as fading.

##### B3. Pins and member rows do not respond to taps (P2)

**Fix:** tapping a member moves the map to them and opens a small detail view with last seen, distance, battery level and "Open in Google Maps". This replaces the "Maps" button repeated on every row. Battery level is already uploaded but never shown; "Battery 12%" explains why a friend went quiet. It is as old as the position, so show it next to "last seen".

##### B4. The map loses its position (P2)

Rotating the phone or switching between the free and Google maps creates a new map and zooms to fit everyone again.

**Fix:** keep the camera position in `TripMapState`, save it across rotation, and share it between both maps. Fit everyone automatically only on the first open.

##### B5. Map type controls are unclear (P2)

Two separate chips, "Google map" and "Satellite", give four combinations, and the choice is forgotten on leaving. "Offline map" is disabled in Google mode with no reason given.

**Fix:** one layers button that opens a short list of map types, with a note on which can be saved offline. Remember the choice.

##### B6. Setting a destination is hard to discover and check (P2)

- Long-press is explained only in small text, which disappears once a destination exists.
- When a member who is not the owner long-presses, nothing happens.
- The naming dialog covers the spot just chosen.
- Search results are full addresses in plain buttons, so the useful part is hard to find.
- The search spinner is full size inside the dialog.
- After Phase 4A the owner sees four text buttons of equal weight: Search, Remove, Find in Google Maps and Paste location. Nothing shows that the last two are steps of one task.

**Fix:** show a temporary pin with "Set destination here" in the sheet. Move search to a full-height sheet with the place name in bold and the address below it. Tell other members "Only the trip owner can set the destination". Replace the owner's buttons with one "Set destination" or "Change" button. It opens the search sheet, which also holds "Find in Google Maps", then "Paste location", as numbered steps. Move Remove into the same sheet.

#### C: Look, layout and flow

##### C1. Theme is incomplete (P2)

`ui/theme/Theme.kt` sets about half of the colour roles. The rest fall back to Material's purple defaults, so dialogs and selected chips look lavender in a teal app *(confirm on phone)*.

**Fix:**
- Define `secondaryContainer`, `tertiary`, all `surfaceContainer` levels, `outline`, `outlineVariant`, `error` and `errorContainer` for light and dark.
- Define `headlineSmall`, `headlineMedium`, `titleLarge`, `bodyMedium`, `bodySmall` and `labelSmall`, which screens use but `Type.kt` does not set.
- Add spacing constants (4, 8, 16, 24, 32) and one card shape.
- Add a dark window background. The current one is always light, which causes a white flash at launch in dark mode.

##### C2. No top bars or consistent back button (P2)

No screen has a title bar. "Back" is a text button at the bottom, below the fold on longer screens.

**Fix:** a `TopAppBar` with title and back arrow on the trip list, create and trip screens. Put rarely used actions in its menu. The outer `Scaffold` in `MainActivity.kt` adds padding to every screen, so each screen should own its scaffold; the map cannot be full screen otherwise.

##### C3. Trip screen gives everything the same weight (P2)

`ActiveTrip.kt` stacks up to four full-width buttons. "Open map" and "Share invite" are equally strong, and members are at the bottom.

**Fix, in this order:**
1. Destination card with a small "Go" button.
2. **Open map**, the only filled button.
3. Members, with colour, owner tag and sharing status. That status is already loaded but not shown here.
4. Invite card: code, copy, share and QR.
5. Leave or End trip in the top bar menu, in the error colour.

Also show the sharing state once. Today a banner and a separate "not shared with this trip" line can both appear.

##### C4. Trip list looks like a stack of buttons (P2)

**Fix:** show each trip as a card with its name, code and last opened time, plus a "Sharing" tag when active. Put "Create trip" and "Join trip" side by side below the list, with Join opening its own sheet. Give the empty state both actions. Disable Create until a name is entered, and Join until a code is entered.

##### C5. Home adds a tap and little else (P2, approved)

The route to the map is Home, "Trip room", trip, "Open map". Home shows only the name and colour.

**Fix:** make the trip list the first screen. An avatar in its top bar opens a profile menu with the name, "Change name", the map colour and "Sign out". The menu must stay reachable when the profile or trips fail to load, so the user can always sign out. Add an "Open map" shortcut for the trip being shared, so an ongoing trip is one tap away. Tapping the sharing notification should open that trip's map too.

This replaces the Home step of the Phase 2A screen flow (item 9). Back from the trip list leaves the app.

##### C6. Messages look alike and can be off screen (P2)

Every message on the trip screens is red text at the top, including the neutral "That trip has ended". Joining happens lower down, so its error may appear out of view.

**Fix:** put field errors under the field, use a snackbar for brief results such as "Up to date", and keep banners for lasting conditions such as no signal.

##### C7. Keyboard may cover the join field (P2)

The app draws edge to edge, but no screen adjusts for the keyboard. The code field is low on its screen *(confirm on phone)*.

**Fix:** add `imePadding()` to scrolling forms, and make the keyboard's Done key submit Join, Create and Change name.

##### C8. Content stretches on wide screens (P3)

**Fix:** limit forms and lists to about 600 dp and centre them.

##### C9. Sign-in screen (P3)

It has only a title, tagline and button. If sign-in is cancelled, users are told to check the build's SHA-1.

**Fix:** add the app mark, one line on who can see your location, and a Google-branded button. Show the SHA-1 hint only in debug builds.

#### D: Accessibility

##### D1. Screen reader gaps (P2)

- The QR code has no description.
- Every member's "Maps" button reads the same, without a name.
- The share switch is separate from its label. Make the whole row one toggle.
- Titles are not marked as headings, and new messages are not announced.
- Any new icon buttons need descriptions and 48 dp touch areas.
- `strings.xml` writes "c OpenStreetMap" where © is meant.

##### D2. Member colours fail contrast in places (P2)

| Colour | White text on it | Against dark background |
|---|---|---|
| Orange `#F57C00` | **2.70** | 6.83 |
| Green `#388E3C` | 4.12 | 4.49 |
| Purple `#7B1FA2` | 8.20 | **2.25** |
| Brown `#5D4037` | 9.32 | **1.98** |
| Blue-grey `#455A64` | 7.24 | **2.55** |

Normal text needs 4.5; large text and graphics need 3.0.

**Fix:** choose black or white initials based on the colour, and add a light ring around dots in dark mode. Keep the palette, because the database rules list the same values. Initials on pins also help people who cannot tell the colours apart.

#### E: Architecture

These matter mainly because Phases 5 and 6 add features to the same files.

| ID | Problem | Improvement | Priority | Size |
|---|---|---|---|---|
| E1 | `MapScreen` takes 14 separate values and callbacks. It also builds pins, calculates distances and sorts members while drawing. | Have `MapViewModel` produce one `MapUiState` with ready-to-show members. Split the screen into map, sheet, members and tools. Do this together with B1. | P2 | M |
| E2 | One "room" route holds the list, create and trip screens through internal state. If Android closes the app in the background, the user returns to the list. | Use separate routes: `trips`, `trips/create`, `trip/{code}`, `trip/{code}/map`. This also gives correct back behaviour and lets notifications open a trip. | P2 | L |
| E3 | `RoomRepository` (313 lines) covers rooms, recent trips, destination and connectivity. Connectivity is checked every 3 seconds. | Extract `ConnectivityMonitor` (using Android's network callback), `RecentTripsStore` and `DestinationRepository`. | P2 | M |
| E4 | `TripMap` and `GoogleTripMap` repeat lifecycle, fitting and pin placement code. | Share one pin overlay and one camera state behind a small interface. Do this before B2 and B4, or each fix is written twice. | P2 | M |
| E5 | The same error handling, permission check and database listener code is repeated across files. | One helper for each. `LocationRepository.snapshots` is a good base for the listener. | P3 | S |
| E6 | Only sign-in has a preview, and no view model has tests. | Add light, dark and large-font previews for each screen state. Test the offline launch, ended trip and sharing failure cases. | P2 | M |
| E7 | App backup is on without exclusions, so saved trip codes and sharing state may be copied to a new phone. | Add backup rules that exclude sharing state and cached trip data. | P3 | S |

**Leave as they are:** manual dependency injection, `ViewModel` with `StateFlow`, the single `TripMap` entry point, and the central thresholds file. They suit this app's size. Hilt, multiple modules or a use-case layer would add work without helping users. With 3–5 members, performance tuning is not a priority either.

#### Build order

Starts after Phases 4 and 4A are tested, approved and committed.

| Step | Items | Notes |
|---|---|---|
| 1. Reliability | A1–A5 | Before any visual work |
| 2. Foundation | C1, C2, C7, D2, E5 | Theme, top bars and shared helpers |
| 3. Flow | C5, E2 | Trip list first, separate routes |
| 4. Trip screens | C3, C4, C6, C8, C9, D1 | |
| 5. Map | E4, E1, B1, B4, B5, then B2, B3 | Shared map code before the new layout |
| 6. Destination | B6 | Uses the new map sheet |
| 7. Structure | E3, E6, E7 | Tests for A1, A3 and A4 are written with step 1 |

Icons can be added as small vector files, like the existing flag.

#### Checks on a real phone

- [ ] The app opens on the trip list; "Change name" and "Sign out" work from the avatar, and "Sign out" is reachable when loading fails.
- [ ] Tapping a friend shows last seen, distance and battery level.
- [ ] Airplane mode, force stop, open the app: trips and map are reachable.
- [ ] Owner ends the trip while a friend is on the map: the friend sees "trip has ended".
- [ ] Portrait: the map fills most of the screen with the sheet collapsed.
- [ ] Landscape, split screen and largest font: map visible, every control reachable.
- [ ] Two phones side by side: both people can be identified on the map.
- [ ] Rotate and change map type: the map stays where it was.
- [ ] Dark mode: no white flash, no lavender, all member colours visible.
- [ ] Keyboard open: code field and Join button visible.
- [ ] TalkBack: join a trip, start sharing and open the destination without looking.
- [ ] Attribution and Google's logo visible at every sheet position.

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
| 4 | Only the owner sets the destination; everyone opens it in Google Maps | Done |
| 4A | Find in Google Maps and paste the location; phone search first | Done |
| 4B | UI improvements with Claude Opus 5.6: reliability fixes, trip list as first screen, map with bottom sheet, grouped pins, member details with battery level, theme, accessibility, code structure | Done, approved |
