# Architecture

The repo stays a Kotlin Multiplatform build, but only to share code between the Android app and the JVM server. The iOS target gets switched off until it's needed.

Scoring is event-sourced: every delivery is an immutable event. Scorecards, stats, partnerships and points tables are projections the server builds from those events.

```mermaid
flowchart LR
  subgraph Android["Android app (Jetpack Compose)"]
    UI[Screens + DesiTheme] --> VM[ViewModels]
    VM --> Q[Ktor API client]
  end
  subgraph Core["core (KMP: android + jvm)"]
    R[Scoring rules engine]
    D[API DTOs]
  end
  subgraph Server["Ktor server"]
    API[REST /v1] --> SVC[Services]
    WS[WebSocket live feed] --> SVC
    SVC --> DB[(Postgres via Exposed)]
    SVC --> PROJ[Projections: scorecard, stats, points table]
  end
  Q -- "POST each delivery (idempotent)" --> API
  WS -- "score updates" --> VM
  VM -.uses.-> R
  SVC -.uses.-> R
  FA[Firebase Auth] -- ID token --> API
  SVC --> FCM[FCM push]
  SVC --> IMG[(Photos: images table for now)]
```

## Stack

| Layer | Choice | Notes |
|---|---|---|
| Android UI | Jetpack Compose, Material 3 + `DesiTheme`, Navigation 3 | Single activity, edge-to-edge, min SDK 26. The back stack is a list of `@Serializable` `NavKey` routes (`navigation/AppNavigation.kt`); each entry gets its own saved state and ViewModels. Sign-in and onboarding sit outside it, driven by the session |
| Android data | Ktor client, DataStore, Koin, Coil 3 | No local database: scoring is online, and each ball is saved on the server before the next. The signed-in profile is kept in local settings so the app opens without a connection (`ProfileCache`) |
| Shared | `core`: `DeliveryRules`, DTOs, validation | The same code checks a ball on the device and on the server |
| Server | Ktor 3, Exposed, Postgres (H2 for tests; CI also runs them on Postgres via `TEST_POSTGRES_URL`), Flyway | All scoring rules and permission checks live here. Database chosen by `DATABASE_URL` |
| Auth | Firebase Auth on device, Firebase Admin SDK token check on the server | Phone OTP and Google sign-in |
| Realtime | Ktor WebSockets, one channel per match; the app polls if the socket drops, and holds the socket only while the screen is on show (`util/WhileWatched.kt`) | Followers subscribe; scorers write over REST. Each change sends the whole scorecard. Subscribers live in the server's memory (`LiveMatches`), which is right for one instance; a second instance needs Postgres LISTEN/NOTIFY (or similar) between them |
| Push / crashes | FCM, Crashlytics | |
| Photos | Profile photos and team logos, resized to 512 px JPEG on the phone, kept in an `images` table and served from `/images/{id}` | An interim choice that needs no cloud setup. Move to object storage (GCS or R2) along with the hosting decision; only `ImageStore` changes |
| Infra | Cloud Run + Cloud SQL, or Fly.io + Neon | Undecided; one container either way. GitHub Actions for CI |

See [ADR 0001](decisions/0001-backend-stack.md) for why there is no Supabase or Firestore.

## Modules

```
core/                 shared rules engine + DTOs (android + jvm targets)
server/               Ktor app: routes, auth, services, stores, migrations
app/shared/           Android app code (to be split into feature modules as it grows)
app/androidApp/       Android entry point
app/designsystem/     :app:designsystem: Crease tokens, fonts, components (see design-system.md)
```

## Core entities

- `User` (profile, role, batting style, bowling style)
- `Player` (profile ID: a user's UID, or a claimable placeholder; see [ADR 0002](decisions/0002-player-identity.md))
- `Team`, `TeamMember` (role: admin / member)
- `Match` (type, overs, ball type, pitch type, venue, start time, status)
- `MatchSquad` (player, isCaptain, isKeeper, status)
- `Toss`
- `Innings`
- `Delivery` (innings, seq, over, ball, striker, non-striker, bowler, runs, extra type, extra runs, wicket type, dismissed player, fielder, fielding zone)
- `Tournament`, `TournamentTeam`, organisers; fixtures are `Match`es with a `FixtureInfo` ([ADR 0003](decisions/0003-tournament-fixtures.md))
- `Follow`, `Notification`
- Projections (server-written only): `Scorecard`, `Partnership`, `PlayerStats`, `PointsTable`, `MvpPoints`

## Scoring contract

- The client sends a `Delivery` with a client-generated, per-innings `seq`. The server rejects gaps and duplicates, so retries are safe.
- Undo is a `VoidDelivery` event. Nothing is ever deleted.
- Only the match's scorers can write. There is one active scorer at a time, and the role can be handed over.
- Every write returns the new innings state, so the client never computes the score on its own.
- `DeliveryRules` in `core` validates a delivery before it leaves the device, and again on the server.
- Each match carries its own `MatchRules`, chosen at creation and fixed after: last man stands, when retired batters may return, retiring at a score, overs per bowler, back-to-back overs, wide and no-ball penalties and re-bowling, and free hits. Restrictions are `OFF`, `WARN` (the app asks the scorer, then records the ball anyway) or `ENFORCE` (refused on the device and the server). Penalties and re-bowling are stored on each `Delivery`, so a ball describes itself without the rules.
- Rain revisions are `ReviseTarget` events: in the first innings they cut both innings' overs, in the chase they set its overs and target. The app takes the target as given (DLS, a par table or agreement) and judges the result against par, target − 1. `Declare` ends an innings early.
