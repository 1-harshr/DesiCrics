# Bugs found

Tested 9 Dec 2026 on a Pixel 9 emulator (Android API 36), `localDebug` build against the local server. Use cases and pass/fail for each are in `USE_CASES.md`.
Each bug has a video in `videos/` (named after its ID) and a screenshot in `screens/`.

| ID | Severity | Summary |
|---|---|---|
| BUG-11 ([#18](https://github.com/1-harshr/DesiCrics/issues/18)) | **Critical** | Simple mode: a newly created match can never be scored |
| BUG-02 ([#19](https://github.com/1-harshr/DesiCrics/issues/19)) | Medium | Full-mode new match allows the same name for both teams |
| BUG-03 ([#20](https://github.com/1-harshr/DesiCrics/issues/20)) | Medium | Chasing: target / "need X off Y" cut off on the scoring screen |
| BUG-07 ([#21](https://github.com/1-harshr/DesiCrics/issues/21)) | Medium | New tournament missing from the Tournaments tab until app restart |
| BUG-08 ([#22](https://github.com/1-harshr/DesiCrics/issues/22)) | Medium | Last admin can leave a team, leaving an ownerless 0-player team |
| BUG-09 ([#23](https://github.com/1-harshr/DesiCrics/issues/23)) | Medium | "Looking for" posts accept past dates and are then invisible to others |
| BUG-04 ([#24](https://github.com/1-harshr/DesiCrics/issues/24)) | Low–Med | Me → Teams empty state has no create/join action |
| BUG-01 ([#25](https://github.com/1-harshr/DesiCrics/issues/25)) | Low | Onboarding city step opens scrolled, hiding title and Back |
| BUG-05 ([#26](https://github.com/1-harshr/DesiCrics/issues/26)) | Low | Light mode: dark status-bar icons on the dark header |
| BUG-06 ([#27](https://github.com/1-harshr/DesiCrics/issues/27)) | Low | Home says "No matches yet" right after you finish a match |
| BUG-10 ([#28](https://github.com/1-harshr/DesiCrics/issues/28)) | Low | Directory add: vague "check your connection" error for a short phone number |

UX and polish issues (32, including the minor ones) are in `UX_ISSUES.md`.

## BUG-01 · Onboarding "Where do you play?" step opens scrolled down, hiding its title and Back button
- **Severity:** Low (cosmetic / orientation)
- **Use case:** A9 / A7 onboarding, step 2 (city)
- **Steps:** New user signs in → Step 1 (name, number) → Continue.
- **Expected:** Step 2 opens at the top: Back arrow, "Where do you play?" title, subtitle, progress bar.
- **Actual:** The page is already scrolled so the title and Back arrow are off-screen; only "…your city." and the progress bar show. Happens every time (also after Back → Continue).
- **Cause:** `ui/components/CityField.kt:105` calls `bringIntoView()` on the suggestion list as soon as it is shown. With `popularWhenEmpty = true` the popular-cities list shows immediately, so the step scrolls on entry. Only bring into view while the field is focused / the user is typing.
- **Video:** `videos/BUG-01-onboarding-step-opens-scrolled.mp4` · Screenshot: `screens/BUG-01.png`

## BUG-02 · New match accepts the same team name for both sides ("QA Lions vs QA Lions")
- **Severity:** Medium
- **Use case:** C1 create a match, teams
- **Steps:** Home → New match → Team A name "QA Lions", add 2 guests → Continue → Team B name "QA Lions", add 2 guests → Continue.
- **Expected:** Team B is rejected (e.g. "Pick a different name from Team A"), since scorecards, the toss, the result ("QA Lions won by…") and the feed can't tell the sides apart.
- **Actual:** Step 3 "Match details" shows "QA Lions VS QA Lions" and the match can be started.
- **Note:** Simple mode's one-page form already blocks this ("The teams need different names."), so only the Full-mode wizard is missing the check.
- **Video:** `videos/BUG-02-same-team-name-both-sides.mp4` (also shows the guest-player flow) · Screenshot: `screens/BUG-02.png`

## BUG-03 · While chasing, the Live scoring screen cuts off the target and "need X off Y"
- **Severity:** Medium (the scorer's key number in a chase is never visible while scoring)
- **Use case:** D8 second innings
- **Steps:** Score the first innings to the end → second innings starts → stay on the Live tab (the scoring pad).
- **Expected:** "Target 20 · Need 16 off 11 balls" visible on the scoring screen.
- **Actual:** The one-line header under the score reads "0.0 / 2 ov · CRR 0.00 · Powerplay · Tar…". Target and equation are ellipsised away on a Pixel 9 (1080 px wide), and longer for real matches (e.g. "12.3 / 20 ov · CRR 7.84 · RRR 9.10 …"). The text exists (accessibility shows "Target 20 · Need 20 off"), and the Scorecard tab's expanded header does show it in full.
- **Fix idea:** Give target/need its own line on the collapsed scoring header, or drop "Powerplay"/CRR first when space is short.
- **Video:** `videos/BUG-03-chase-target-truncated.mp4` · Screenshot: `screens/BUG-03.png`

## BUG-04 · Me → Teams empty state tells you to make or join a team but has no button to do either
- **Severity:** Low–Medium (dead end for new users)
- **Use case:** G1 profile tabs / F1 teams
- **Steps:** New user with no team → Me → Teams tab.
- **Expected:** "Create a team" and "Join with a code" actions (or a link to the Teams screen).
- **Actual:** Card reads "You're not in any teams yet. Make one for your side, or join with a code from your captain." with no action. The Teams screen is only reachable from the small "Teams" tile on Home.
- **Video:** `videos/BUG-04-teams-empty-state-no-action.mp4` (also covers editing the profile; the city accepts free text such as "Atlantis") · Screenshot: `screens/BUG-04.png`

## BUG-05 · Light mode: status bar icons turn dark on top of the dark (maroon) header and are hard to read
- **Severity:** Low (legibility)
- **Use case:** G3 themes / K4 light & dark
- **Steps:** Me → Settings → Theme → Red Ball → set the phone to light mode → Me tab, scroll so the header collapses (also on the match screen header).
- **Expected:** Light status bar icons wherever a dark brand header sits under the status bar.
- **Actual:** Clock, signal and battery icons are drawn dark on the dark red header (see screenshot, top left "10:24").
- **Video:** `videos/BUG-05-status-bar-contrast-light.mp4` · Screenshot: `screens/BUG-05.png`

## BUG-06 · After you finish a match, Home says "No matches yet / Matches you start show up here"
- **Severity:** Low (misleading copy; looks like the match was lost)
- **Use case:** B3 your matches
- **Steps:** Create and score a match to its result → go to Home.
- **Expected:** The just-finished match under "Recent matches", or at least copy that doesn't claim you have none.
- **Actual:** Home shows the empty state "No matches yet. Matches you start show up here, live while you score." `HomeScreen.kt:192` only lists `feed.mine`, which the server filters to unfinished matches (`SocialService.feed`). The match is only visible in Me → Matches or Feed.
- **Screenshot:** `screens/BUG-06.png` (light mode, right after the QA Lions vs QA Tigers result)

## BUG-07 · A tournament you just created doesn't appear in the Tournaments tab until you restart the app
- **Severity:** Medium (organisers think the tournament wasn't saved)
- **Use case:** I1 / I2 tournaments
- **Steps:** Tournament tab → New tournament → name "QA Cup", Knockout → Create tournament → (add teams) → Back.
- **Expected:** "Your tournaments → QA Cup · Organiser" at the top of the tab.
- **Actual:** The tab still shows "No tournaments yet". Pulling down doesn't reload. After force-stopping and reopening the app, QA Cup appears under "Your tournaments". The DB row exists the whole time.
- **Cause:** `TournamentsViewModel.create()` (`ui/tournament/TournamentViewModels.kt:77`) only calls `onCreated(id)`; it neither inserts the result into `state.tournaments` nor calls `retry()`, and the list loads only in `init`. Reload after create (and ideally on return to the tab).
- **Video:** `videos/BUG-07-new-tournament-missing-from-list.mp4` · Screenshot: `screens/BUG-07.png`

## BUG-08 · The last admin can leave a team, leaving an ownerless "0 players" team nobody can manage or delete
- **Severity:** Medium (orphaned data visible to everyone; join requests go nowhere)
- **Use case:** F1 / F2 teams
- **Steps:** Home → Teams → New team "QA Orphan" → Create → ⚙ Team settings → Leave team → Leave team.
- **Expected:** The only admin can't leave without handing over admin, or leaving deletes the empty team (or offers "Delete team"). The confirmation should say what will happen, and should have a Cancel button.
- **Actual:** Leaving succeeds. "QA Orphan · 0 players" stays in everyone's "Other teams" and in search. Its page shows "Ask to join", but there's no admin to accept. There's no "Delete team" in Team settings at all.
- **Also seen:** New team accepts an existing name ("Baner Blasters" twice in Pune), so search shows two identical names.
- **Video:** `videos/BUG-08-orphan-team-after-last-admin-leaves.mp4` · Screenshot: `screens/BUG-08.png`

## BUG-09 · "Looking for" posts accept a past date, and those posts are then invisible to everyone else
- **Severity:** Medium (a post silently goes nowhere)
- **Use case:** H6 community
- **Steps:** Feed → Community (top right) → Post what you need → An umpire → pick 2 December (today is 9 December) → details → Post.
- **Expected:** Past days are disabled in the calendar (or the server rejects them with a message).
- **Actual:** The post is saved and shows under "Your posts · 02/12". The server only lists posts dated from today on (`CommunityService.open`: "yesterday's are history"), so no one in Pune ever sees it. The poster gets no hint.
- **Also:** Right after you post, the page still says "Nothing posted for this city yet. Be the first." The city list deliberately hides your own posts (`CommunityScreen.kt:130`), so the copy should be something like "No one else has posted in Pune yet."
- **Video:** `videos/BUG-09-community-post-past-date.mp4` · Screenshot: `screens/BUG-09.png`

## BUG-10 · Directory "Add" fails with a vague "check your connection" error when the phone number is too short
- **Severity:** Low
- **Use case:** H6 directory
- **Steps:** Feed → Community → Directory → Add to the directory → Name "QA Ground", Contact number "12" → Add.
- **Expected:** An error on the phone field, e.g. "Enter a 10-digit number".
- **Actual:** "That didn't work. Check the details and your connection." under the form, with nothing marking the bad field, and a hint about the connection that's wrong. (Separately, a 12-digit number "129876512345" was then accepted and saved, so the length check isn't strict either.)
- **Video:** `videos/BUG-10-directory-vague-error.mp4` · Screenshot: `screens/BUG-10.png`

## BUG-11 · CRITICAL · Simple mode: a match you create can never be scored ("Only the scorer can update this match")
- **Severity:** Critical (Simple mode's one job, scoring a match, is broken)
- **Use case:** J2 / J3 Simple mode new match and scoring
- **Steps:** Me → Settings → App mode → Simple → Home → New match → Team A "Reds" + R1, R2 → Team B "Blues" + B1, B2 → toss → Start match.
- **Expected:** The scoring screen asks for the openers and bowler, and the run pad works.
- **Actual:** The match opens with three "Pick" rows that do nothing, no run pad, and the caption "Only the scorer can update this match. Scores refresh on their own." Home lists it as "NOT STARTED". Reopening doesn't help. The creator *is* `scorer_uid` in the DB, but the match `status` is `SCHEDULED`.
- **Cause:** `NewMatchViewModel.create()` always sends `pending = true` (since `ffb4ba8` "defer toss until play starts"). Full mode then starts the match from the toss screen, but Simple mode goes straight to `SimpleMatchScreen`. `MatchViewModel` line 455 sets `isScorer = … && status != SCHEDULED`, so the scorer is locked out. The server log shows only `POST /matches`, never a start/toss call. Workaround: switch to Full mode and open the match; its toss screen has "Start match". Fix: in Simple mode create with `pending = false` (it already has the toss), or start the match right after creating it.
- **Video:** `videos/BUG-11-simple-mode-match-cannot-be-scored.mp4` · Screenshot: `screens/BUG-11.png`

