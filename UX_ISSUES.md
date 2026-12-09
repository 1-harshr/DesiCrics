# UX issues

Usability and polish problems found during the same test pass (9 Dec 2026). These aren't functional bugs (see `BUGS.md`), but each makes the app harder or more confusing to use.

**Impact:** Medium = slows down or trips up a real task · Low = confusing, but users get there · Minor = polish.

| ID | Impact | Area | Issue |
|---|---|---|---|
| UX-01 ([#29](https://github.com/1-harshr/DesiCrics/issues/29)) | Medium | Sign-in | The only working sign-in button is below the fold |
| UX-02 ([#30](https://github.com/1-harshr/DesiCrics/issues/30)) | Medium | Scoring | Free hit: the wicket sheet offers dismissals that aren't allowed |
| UX-03 ([#31](https://github.com/1-harshr/DesiCrics/issues/31)) | Medium | Scoring | Wagon-wheel sheet opens half-height and hides part of the field and Skip |
| UX-04 ([#32](https://github.com/1-harshr/DesiCrics/issues/32)) | Medium | Scoring | Closing the "Where did the run go?" sheet silently throws the run away |
| UX-05 ([#33](https://github.com/1-harshr/DesiCrics/issues/33)) | Medium | Offline | The scorer can't open their own live match without a connection |
| UX-06 ([#34](https://github.com/1-harshr/DesiCrics/issues/34)) | Low | Onboarding | No "How will you use DesiCrics?" (Simple vs Full) question |
| UX-07 ([#35](https://github.com/1-harshr/DesiCrics/issues/35)) | Low | Teams | Two different codes per team are easy to mix up |
| UX-08 ([#36](https://github.com/1-harshr/DesiCrics/issues/36)) | Low | Teams | Leave-team confirmation has no Cancel and doesn't explain the consequences |
| UX-09 ([#37](https://github.com/1-harshr/DesiCrics/issues/37)) | Low | Teams | Creating a team with an existing name gives no warning |
| UX-10 ([#38](https://github.com/1-harshr/DesiCrics/issues/38)) | Low | Me | Sign out happens on one tap with no confirmation |
| UX-11 ([#39](https://github.com/1-harshr/DesiCrics/issues/39)) | Low | Me | Delete account: the destructive button is styled as the main action |
| UX-12 ([#40](https://github.com/1-harshr/DesiCrics/issues/40)) | Low | Profile | City accepts any text, so feeds and tournaments can end up empty |
| UX-13 ([#41](https://github.com/1-harshr/DesiCrics/issues/41)) | Low | New match | Adding a duplicate guest name silently does nothing |
| UX-14 ([#42](https://github.com/1-harshr/DesiCrics/issues/42)) | Low | Scoring | An innings ends with no announcement |
| UX-15 ([#43](https://github.com/1-harshr/DesiCrics/issues/43)) | Low | Tournaments | No pull-to-refresh on the Tournaments tab |
| UX-16 ([#44](https://github.com/1-harshr/DesiCrics/issues/44)) | Low | Tournaments | Ambiguous date "Starts 05/12", and "Taking teams" after the start date |
| UX-17 ([#45](https://github.com/1-harshr/DesiCrics/issues/45)) | Low | Simple mode | Simple Home shows tournament fixtures under "Your matches" |
| UX-18 ([#46](https://github.com/1-harshr/DesiCrics/issues/46)) | Low | Landscape | In landscape the match header fills most of the screen |
| UX-19 ([#47](https://github.com/1-harshr/DesiCrics/issues/47)) | Minor | Search | Search box isn't focused when Search opens |
| UX-20 ([#48](https://github.com/1-harshr/DesiCrics/issues/48)) | Minor | Scoring | Previous over's balls stay under the new bowler |
| UX-21 ([#49](https://github.com/1-harshr/DesiCrics/issues/49)) | Minor | Scoring | Tapping the pitch in the middle of the field does nothing |
| UX-22 ([#50](https://github.com/1-harshr/DesiCrics/issues/50)) | Minor | Match | Run-out ball shows "W", not "1W" |
| UX-23 ([#51](https://github.com/1-harshr/DesiCrics/issues/51)) | Minor | Match | MVP list can't tell same-named players apart |
| UX-24 ([#52](https://github.com/1-harshr/DesiCrics/issues/52)) | Minor | Match | "Play now" match still says "Time to be set" |
| UX-25 ([#53](https://github.com/1-harshr/DesiCrics/issues/53)) | Minor | Profile | Finished match still says "You're scoring" |
| UX-26 ([#54](https://github.com/1-harshr/DesiCrics/issues/54)) | Minor | Profile | Phone number shown in two formats |
| UX-27 ([#55](https://github.com/1-harshr/DesiCrics/issues/55)) | Minor | Tournaments | Empty state repeats itself |
| UX-28 ([#56](https://github.com/1-harshr/DesiCrics/issues/56)) | Minor | Tournaments | Disabled "Create tournament" doesn't say why |
| UX-29 ([#57](https://github.com/1-harshr/DesiCrics/issues/57)) | Minor | Community | Directory phone field silently strips letters |
| UX-30 ([#58](https://github.com/1-harshr/DesiCrics/issues/58)) | Minor | Settings | Theme picker hides two of the five themes with no scroll hint |
| UX-31 ([#59](https://github.com/1-harshr/DesiCrics/issues/59)) | Minor | Notifications | Mixed timestamp formats |
| UX-32 ([#60](https://github.com/1-harshr/DesiCrics/issues/60)) | Minor | Home | Pull-to-refresh on Home gives no visible response |

## UX-01 · The only working sign-in button is below the fold
- **Impact:** Medium · **Area:** Sign-in · **Use case:** A4
- Phone login is disabled for now, but the sign-in screen leads with "Sign in with your mobile". On a 1080×2424 screen "Continue with Google" is cut off by the gesture bar until you scroll. While phone login is off, put Google first or hide the phone form.
- Screenshot: `screens/UX-01.png` · Video: `videos/walkthroughs/signin-cancel-onboarding-start.mp4`

## UX-02 · Free hit: the wicket sheet offers dismissals that aren't allowed
- **Impact:** Medium · **Area:** Scoring · **Use case:** D3/D4
- On a free hit (Standard rules) the sheet still lists Bowled, Caught, LBW, Stumped and Hit wicket. You only learn it's not allowed after tapping Out ("It's a free hit: the batter can't be out that way."). Disable or hide those options on a free hit.
- Screenshot: `screens/UX-02.png` (and `screens/82.png` for the message shown after tapping Out)

## UX-03 · Wagon-wheel sheet opens half-height and hides part of the field and Skip
- **Impact:** Medium · **Area:** Scoring · **Use case:** D6
- After tapping a run without choosing a region, "Where did the 1 run go?" opens half-expanded. Fine leg, Third man and the Skip button sit below the screen edge until you drag the sheet up. Open it fully expanded.
- Screenshot: `screens/UX-03.png`

## UX-04 · Closing the "Where did the run go?" sheet silently throws the run away
- **Impact:** Medium · **Area:** Scoring · **Use case:** D6
- Tap 2 → sheet opens → tap outside it. The sheet closes and no ball is recorded, with no message. A scorer in a hurry loses a ball without noticing. Either record the run without a region or say "Not saved".
- Screenshot: `screens/UX-04.png`

## UX-05 · The scorer can't open their own live match without a connection
- **Impact:** Medium · **Area:** Offline · **Use case:** K2
- With the server unreachable, opening the match shows "This match didn't load" and nothing can be scored. Gully grounds often have poor signal, so the scorer is stuck until it comes back. (Home handles it well: "You're offline. Showing what we had.")
- Screenshot: `screens/UX-05.png`

## UX-06 · No "How will you use DesiCrics?" (Simple vs Full) question
- **Impact:** Low · **Area:** Onboarding · **Use case:** A10
- docs/simple-mode.md says new sign-ups pick Simple or Full after the profile steps, with Simple preselected. Onboarding ends on "Follow cricket near you" and drops everyone into Full mode, so Simple mode is only discoverable in Settings.
- Screenshot: `screens/UX-06.png` · Video: `videos/walkthroughs/onboarding-pass.mp4`

## UX-07 · Two different codes per team are easy to mix up
- **Impact:** Low · **Area:** Teams · **Use case:** F3
- The team page shows a "Team code, for finding the team" (3508 1898) and Invite shows a separate 6-letter invite code (HMWRCB). Onboarding asks for "Your team's name or code" and separately "Have an invite code?". Players will paste the wrong one; label which one to share.
- Screenshot: `screens/UX-07.png`

## UX-08 · Leave-team confirmation has no Cancel and doesn't explain the consequences
- **Impact:** Low · **Area:** Teams · **Use case:** F2
- The sheet says only "Leave Baner Blasters?" with a single "Leave team" button. It doesn't say what happens when you're the only admin (see BUG-08). Add Cancel and an explanation.
- Screenshot: `screens/UX-08.png` · Video: `videos/BUG-08-orphan-team-after-last-admin-leaves.mp4`

## UX-09 · Creating a team with an existing name gives no warning
- **Impact:** Low · **Area:** Teams · **Use case:** F1
- "Baner Blasters" (Pune) already exists. Creating another "Baner Blasters" succeeds silently, so search, rankings and tournament entry show two identical names.
- Screenshot: `screens/UX-09.png`

## UX-10 · Sign out happens on one tap with no confirmation
- **Impact:** Low · **Area:** Me · **Use case:** G6
- Me → Sign out signs you out immediately. It sits right above Delete account in a long list, so it's easy to hit while scrolling. Every other destructive action here asks first.
- Screenshot: `screens/UX-10.png` · Video: `videos/walkthroughs/signout-signin-pass.mp4`

## UX-11 · Delete account: the destructive button is styled as the main action
- **Impact:** Low · **Area:** Me · **Use case:** G7
- The confirmation's filled gold "Delete my account" button looks like the normal primary action, and Cancel is the outlined secondary. Use the destructive (red) style for delete.
- Screenshot: `screens/UX-11.png`

## UX-12 · City accepts any text, so feeds and tournaments can end up empty
- **Impact:** Low · **Area:** Profile · **Use case:** G2
- Edit profile → City "Atlantis" saves fine. The feed, tournaments, rankings and community are all scoped by city, so a typo quietly empties them. Require picking from the suggestions, or warn about unknown cities.
- Screenshot: `screens/UX-12.png` · Video: `videos/BUG-04-teams-empty-state-no-action.mp4`

## UX-13 · Adding a duplicate guest name silently does nothing
- **Impact:** Low · **Area:** New match · **Use case:** C2
- Add a player → Guest → "Alpha" when Alpha is already in the lineup: the field clears, the count stays at 3, no message.
- Screenshot: `screens/UX-13.png` · Video: `videos/BUG-02-same-team-name-both-sides.mp4`

## UX-14 · An innings ends with no announcement
- **Impact:** Low · **Area:** Scoring · **Use case:** D8
- When the last wicket falls (all out), the app goes straight to "Who's on strike?" for the second innings. There's no "QA Lions 19 all out · Target 20" moment for the scorer to confirm or undo.
- Screenshot: `screens/UX-14.png`

## UX-15 · No pull-to-refresh on the Tournaments tab
- **Impact:** Low · **Area:** Tournaments · **Use case:** I1
- Pulling down does nothing, which makes BUG-07 (new tournament missing) worse: there's no way to reload short of restarting the app.
- Screenshot: `screens/UX-15.png` · Video: `videos/BUG-07-new-tournament-missing-from-list.mp4`

## UX-16 · Ambiguous date "Starts 05/12", and "Taking teams" after the start date
- **Impact:** Low · **Area:** Tournaments · **Use case:** I1
- 05/12 could be 5 Dec or 12 May. Written dates ("5 Dec") avoid that. On 9 Dec the card still says "Taking teams" for a league that started on 5 Dec.
- Screenshot: `screens/UX-16.png`

## UX-17 · Simple Home shows tournament fixtures under "Your matches"
- **Impact:** Low · **Area:** Simple mode · **Use case:** J1
- In Simple mode (where tournaments are hidden) Home lists "Kothrud Kings vs Baner Blasters · NOT STARTED", a QA Cup fixture, with no context about where it came from.
- Screenshot: `screens/UX-17.png`

## UX-18 · In landscape the match header fills most of the screen
- **Impact:** Low · **Area:** Landscape · **Use case:** K3
- Rotated, the score header takes about two-thirds of the height. Only the tabs and "At the crease" are visible, and you have to scroll for everything else.
- Screenshot: `screens/UX-18.png`

## UX-19 · Search box isn't focused when Search opens
- **Impact:** Minor · **Area:** Search · **Use case:** H2
- Home → Search: you have to tap the field before typing. Autofocus with the keyboard up is expected on a dedicated search screen.
- Screenshot: `screens/UX-19.png`

## UX-20 · Previous over's balls stay under the new bowler
- **Impact:** Minor · **Area:** Scoring · **Use case:** D2
- After an over, the new bowler shows 0.0-0-0-0, but the ball strip beneath still shows the last over (1 4 wd 5nb • 2 6 1) until the first ball. It reads as if the new bowler bowled them.
- Screenshot: `screens/UX-20.png`

## UX-21 · Tapping the pitch in the middle of the field does nothing
- **Impact:** Minor · **Area:** Scoring · **Use case:** D6
- The centre strip of the wagon-wheel field isn't a region. Tapping it gives no feedback, and the next run tap opens the "where did it go" sheet.
- Screenshot: `screens/UX-21.png`

## UX-22 · Run-out ball shows "W", not "1W"
- **Impact:** Minor · **Area:** Match · **Use case:** E1
- Overs tab: a run-out with 1 run completed appears as plain "W" in the over strip. The commentary has it right ("1 run, then OUT!").
- Screenshot: `screens/UX-22.png`

## UX-23 · MVP list can't tell same-named players apart
- **Impact:** Minor · **Area:** Match · **Use case:** E3
- "Alpha" appears twice (one per team) with no team label. There's also no explanation of the tie-break between Bravo and Delta (both 20.0, Bravo is player of the match).
- Screenshot: `screens/UX-23.png`

## UX-24 · "Play now" match still says "Time to be set"
- **Impact:** Minor · **Area:** Match · **Use case:** C5
- Step 3 "Play now" → the toss screen header shows a calendar chip "Time to be set".
- Screenshot: `screens/UX-24.png`

## UX-25 · Finished match still says "You're scoring"
- **Impact:** Minor · **Area:** Profile · **Use case:** G1
- Me → Matches: the completed QA Lions vs QA Tigers card reads "2 overs · You're scoring". Feed and Home cards say the same for finished matches.
- Screenshot: `screens/UX-25.png`

## UX-26 · Phone number shown in two formats
- **Impact:** Minor · **Area:** Profile · **Use case:** G2
- One account shows "+919876500011", another "8823450012" (no country code, no spacing). The edit form shows "98765 00011".
- Screenshot: `screens/UX-26.png`

## UX-27 · Empty state repeats itself
- **Impact:** Minor · **Area:** Tournaments · **Use case:** I1
- Title "No tournaments yet", body "No tournaments yet. Run one, or ask an organiser…".
- Screenshot: `screens/UX-27.png`

## UX-28 · Disabled "Create tournament" doesn't say why
- **Impact:** Minor · **Area:** Tournaments · **Use case:** I2
- With no name the button is greyed out, but the name field is scrolled out of view and nothing marks it as required.
- Screenshot: `screens/UX-28.png`

## UX-29 · Directory phone field silently strips letters
- **Impact:** Minor · **Area:** Community · **Use case:** H6
- Typing "12abc" leaves "12" with no feedback (then fails with BUG-10's vague error).
- Screenshot: `screens/UX-29.png` · Video: `videos/BUG-10-directory-vague-error.mp4`

## UX-30 · Theme picker hides two of the five themes with no scroll hint
- **Impact:** Minor · **Area:** Settings · **Use case:** G3
- The sheet shows Classic, Floodlights and Gully. Red Ball and Scoreboard are only reachable by swiping the row, and nothing suggests the row scrolls (no peeking card).
- Screenshot: `screens/UX-30.png` · Video: `videos/walkthroughs/settings-theme.mp4`

## UX-31 · Mixed timestamp formats
- **Impact:** Minor · **Area:** Notifications · **Use case:** H3
- "30 min ago" next to "19/11 09:37". Use one style (e.g. "19 Nov, 9:37").
- Screenshot: `screens/UX-31.png`

## UX-32 · Pull-to-refresh on Home gives no visible response
- **Impact:** Minor · **Area:** Home · **Use case:** B4
- Pulling down on Home shows no indicator, and with the server down no error appeared until the screen was revisited.
- Screenshot: `screens/UX-32.png`
