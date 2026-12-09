# DesiCrics Android: customer use cases

Tested on: Pixel 9 emulator (API 36), `localDebug` build against the local Ktor server + Postgres.
Status: ✅ works · 🐞 bug (see BUGS.md) · 🎨 UX issue (see UX_ISSUES.md) · ⏭ not tested (reason)

## A. Sign-in and sign-up
- A1 Open the app signed out: sign-in screen shows phone and Google options — ✅
- A2 Phone sign-in: invalid / short number is rejected with a clear message — ⏭ phone login disabled
- A3 Phone sign-in: valid number → OTP screen, wrong code, resend, back to edit number — ⏭ phone login disabled
- A4 Google sign-in: pick an account → signed in — ✅ · 🎨 UX-01
- A5 Google sign-in: cancel the account picker → back on sign-in, no crash, no stuck spinner — ✅
- A6 No network during sign-in → readable error — ⏭
- A7 New user onboarding: name, number, city (one question per screen), validation of empty name — ✅ (BUG-01)
- A8 Onboarding: how you play (role, batting, bowling) — ✅
- A9 Onboarding optional steps: photo, claim players, join/start team, follow, notifications; skip each — ✅
- A10 Onboarding: app mode question (Simple vs Full) — ⚠️ not built (docs describe it; onboarding has no Simple/Full question) · 🎨 UX-06
- A11 Kill and reopen the app mid-onboarding → resumes sensibly — ⏭
- A12 Returning user signs in → lands on Home, no onboarding — ✅

## B. Home
- B1 Greeting, profile avatar, search, notifications bell — ✅
- B2 Start-a-match card → New match — ✅
- B3 Your live/recent matches listed, tap opens match — 🐞 BUG-06
- B4 Pull to refresh / empty state for a new user — ✅ empty state; pull-to-refresh not confirmed · 🎨 UX-32

## C. Create a match (Full mode)
- C1 Step 1 teams: pick saved teams or type new names; same team on both sides rejected — 🐞 BUG-02
- C2 Step 2 squads: add players, minimum players validation — ✅ (duplicate guest silently ignored) · 🎨 UX-13
- C3 Step 3 rules: overs, ball type, pitch, venue, start time, presets (Relaxed/Gully/Club/Standard) — ✅
- C4 Back navigation between steps keeps entered data — ✅
- C5 Create → toss sheet → winner + decision → scoring screen — ✅ · 🎨 UX-24

## D. Scoring
- D1 Pick openers and bowler — ✅
- D2 Score runs 0-6, boundaries, the over completes after 6 legal balls, new bowler prompt — ✅ · 🎨 UX-20
- D3 Extras: wide, no-ball (+ free hit), byes, leg byes — ✅ (wide, no-ball, free hit) · 🎨 UX-02
- D4 Wicket sheet: bowled, caught (fielder), run out (who), new batter prompt — ✅ (caught, run out, free-hit bowled blocked) · 🎨 UX-02
- D5 Undo last ball, undo across over boundary — ✅
- D6 Wagon wheel tap-first flow — ✅ (sheet opens half-height) · 🎨 UX-03, UX-04, UX-21
- D7 Bowler can't bowl back-to-back overs (rule warn/enforce) — ✅
- D8 End innings → second innings with target; chase completes → result — 🐞 BUG-03 · 🎨 UX-14
- D9 End match early (no result / concession / walkover / called off) — ✅ walkover
- D10 Leave and come back to scoring (state preserved); rotate / background — ✅ survives force-stop

## E. Match detail
- E1 Live tab, scorecard, commentary, overs, squads, info — ✅ · 🎨 UX-22
- E2 Share result / share studio — ✅ (save to gallery)
- E3 Finished match shows result and player of the match — ✅ · 🎨 UX-23

## F. Teams
- F1 Teams list, create team (name validation, duplicate) — ✅ · 🎨 UX-09
- F2 Team page: members, add by search / phone, admins — ⏭ add by phone not tested · 🎨 UX-08
- F3 Invite link / QR, join team by code — ✅ · 🎨 UX-07
- F4 Request to join, admin accepts/declines — ✅ request / withdraw

## G. Profile (Me)
- G1 Profile tabs: Matches / Teams / Stats — 🐞 BUG-04 · 🎨 UX-25
- G2 Edit profile: name, city, role, styles; validation; save persists — ✅ · 🎨 UX-12, UX-26
- G3 Settings: theme picker (Red Ball, Floodlights, Gully, Scoreboard, Classic; light/dark) — 🐞 BUG-05 · 🎨 UX-30
- G4 Settings: App mode switch Simple ⇄ Full — ✅
- G5 Support form — ✅
- G6 Sign out (and confirm) → sign-in screen — ✅ (no confirmation) · 🎨 UX-10
- G7 Delete account flow (open only, cancel) — ✅ opened & cancelled · 🎨 UX-11

## H. Feed, search, notifications, social
- H1 Feed: live / upcoming / finished, tap opens match — ✅
- H2 Search players, teams, matches; empty results — ✅ · 🎨 UX-19
- H3 Notifications inbox, empty state, tap opens target — ✅ · 🎨 UX-31
- H4 Player page: follow/unfollow, career stats, compare — ✅
- H5 Leaderboards / rankings — ✅
- H6 Community: Looking-for posts (create, respond), directory — 🐞 BUG-09, BUG-10 · 🎨 UX-29

## I. Tournaments
- I1 Tournaments tab list (city), empty state — 🐞 BUG-07 · 🎨 UX-15, UX-16, UX-27
- I2 Create tournament — ✅ · 🎨 UX-28
- I3 Tournament page: fixtures, points table, stats, teams — ✅
- I4 Auction (open) — ⏭ auction not tested

## J. Simple mode
- J1 Switch to Simple: Home + Me tabs only — ✅ · 🎨 UX-17
- J2 Simple new match: one page, teams, overs, toss — 🐞 BUG-11 (critical)
- J3 Simple scoring — 🐞 BUG-11
- J4 Switch back to Full from Home's bottom line — ✅

## K. Cross-cutting
- K1 Back button behaviour from every tab root (goes Home, then exits) — ⏭ not tested
- K2 Server unreachable → readable errors, retry — ✅ clear offline states (scoring needs a connection) · 🎨 UX-05
- K3 Rotation / process death on key screens — ✅ landscape · 🎨 UX-18
- K4 Dark/light theme legibility — 🐞 BUG-05
