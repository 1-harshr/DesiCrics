# Features

Every feature area, what we build, and the phase it lands in. See [roadmap.md](roadmap.md) for levels and exit criteria.

| Area | What we build | Phase |
|---|---|---|
| Sign-in | Google, and email and password with a "Forgot password?" reset email, via Firebase Auth (phone OTP sits behind a build switch); the server verifies the ID token. Signing in clears the sign-in form, so nothing typed is left for the next person after sign-out; until then the open email form and the typed email (never the password) outlast the app being killed in the background. A new password can't start or end with a space. Opened from an invite, match or tournament link while signed out, the sign-in screen says what the link is for ("Sign in to join Wakad Warriors"), and onboarding's team step names the team the invite code is for. No intro carousel: sign-in leads straight to a profile step. | 0 |
| Profile | Name, photo, gender, city, player role, batting style, bowling style. Onboarding is one question per screen: you (name, number, city), how you play, then optional steps for a photo, claiming placeholder players made with your number, joining or starting a team, following top teams and players in your city, and notifications. Claiming and notifications are skipped when there's nothing to offer; following always shows (asking for the city there if it was skipped, or saying so when there's nobody nearby), so the step count never changes partway. The first step shows the signed-in account with a way to use another. Closing the app after the profile is saved resumes onboarding at the same step, or the next one if that step has nothing left to show; if the saved profile can't load then, it offers to try again rather than going on with blanks. | 0 |
| Create match | Three-step wizard: teams → squads → rules. Defaults to T20 with a tennis ball. Rules cover match type, overs, ball type, pitch type, venue, start time, officials and power plays. Playing conditions (last man stands, retired batters returning, retire at a score, overs per bowler, back-to-back overs, wide and no-ball runs and re-bowling, free hits) start from a preset (Relaxed, Gully, Club, Standard) and can each be off, warn or enforce. The overs-per-bowler limit rises for a side too small to bowl every over within it (5 overs between 2 bowlers is 3 each). | 1 |
| Toss | One sheet before the first ball: winner and decision. | 1 |
| Scoring | Thumb-zone run pad, contextual wicket sheet (off a legal ball, wide or no-ball, with runs before a run out off the bat or as byes), byes off a no-ball (scored as no-ball extras, as the laws have it), server-validated undo that names the ball or event it takes back (a declaration, retirement, bowler change, swap of ends, penalty or revised target), substitutes, revise target, end innings, end a match early (no result, concession, walkover, called off). A latecomer who joins after their side has batted fields but doesn't reopen that innings. A batter run out going for another run after the winning run isn't out. Wagon wheel optional. | 1 |
| Match detail | Scorecard, commentary, squads, overs, info. Updates live. The over-by-over commentary shows retirements and declarations where they happened; an over finished by a replacement bowler stays under the bowler who started it, and neither gets a maiden for it. | 1 / 3 |
| Teams | Create team, add members by search, phone number or QR code (a new player whose name, with no number, matches someone in the team is added only after the admin confirms it's a second player of that name; a second player of a name goes in numbered, "Rahul (2)", so squads, scorecards, MVP and insights tell them apart), team admins, invite links that work through WhatsApp. Admins are told when someone joins with the code, and the team page reloads when it comes back into view, when the invite closes and on a pull down. A deleted team's page says so rather than blaming the connection. Your own teams are kept on the phone, so Teams still lists them with no connection. Players who find a team by name ask to join; its admins are notified (once a day at most for the same player) and accept or decline on the team page. The player sees teams they're waiting on under Teams and in their profile, and can withdraw the request after confirming. A request clears however the player gets in: by code, by an admin adding them, by claiming a placeholder, or by being bought or retained at an auction. | 2 |
| Profile tabs | Matches / Teams / Stats on the player's profile. | 2 |
| Settings and support | Edit profile, support form with attachments, sign out, account deletion. Signing out stops the phone getting that account's notifications, even with no connection: the phone then throws its push token away once it's back online and clears from the tray anything that came in meanwhile, and the app shows nothing that still arrives while it's open with nobody signed in. Signing out or deleting the account also clears the app's notifications from the tray, the live score included, and a push for the old account tapped while signed out opens nothing. Deleting an account deletes its login too (the same email, phone or Google account then starts a new account), clears its follows, inbox and push tokens, removes its Looking-for posts and replies (with the number given there) and its uploaded photos (a team logo it uploaded stays with the team), and shows it as "Former player" on every scorecard and in other people's notifications about it. Without the server's Firebase admin key, an older sign-in is asked to sign in again before anything is deleted. | 2 |
| Today feed | My live match pinned first, then followed matches, then nearby. My own matches are kept on the phone, so Home still shows them when it opens with no connection. | 3 |
| Feed | Everyone's, followed or city matches, newest first, filtered by All, Live, Upcoming or Results. Under All, live matches come first. | 3 |
| Follow | Follow teams and players. Public read-only match links. | 3 |
| Notifications | FCM push for match start, followed players' milestones and results (saying who won, then the scores), plus an in-app inbox. Each start, result and milestone is sent once per follower, even if the scorer undoes and re-scores the ball; two players of the same name each get their own milestones. A result is sent again only when it differs from the last one that follower was sent, so a corrected result, or the original put back, always ends up as their latest. When an organiser sets a fixture's time, followers (not the organiser) are told the time (India time in the push, the phone's own in the inbox); a later change says it moved and to when, and clearing it says it no longer has a start time. Tapping a push opens its match, team or tournament, whether the app was open or in the background. Followed live matches show one quiet live-score notification that can be swiped away; it goes when the match stops being live, when they unfollow, or 45 minutes after the last over or wicket. The app asks for notification permission on the onboarding step, never at launch; "Not now" stands, and it asks once more at most, the first time they follow a team or player. Signing in to an account that's already set up skips onboarding, so a phone that has never asked asks once then. If Android has blocked the permission, "Turn on notifications" explains and opens the phone's settings; following someone while notifications are blocked or switched off says so once and offers the settings. Me → Settings has a Notifications row showing whether they're on, which asks or opens the phone's settings. | 3 |
| Share cards | Image cards for scorecards and milestones, sized for WhatsApp status. | 3 |
| Tournaments | Knockout and round robin first, then box league, double out, best of three and custom. Groups, knockouts, points table with NRR, key stats, organisers, registration form. | 4 |
| Player stats | Server-computed career, season and format splits, form chart, player comparison. | 5 |
| MVP points | One documented formula that ranks every player in a match, computed from deliveries. | 5 |
| Leaderboards | Scoped to city, tournament and friends. | 5 |
| Looking for | Post a need (opponent, player, ground, umpire, scorer) with a city and date; others respond, once each, and a post they've answered shows as sent. Whoever runs the post (its author, and a team's admins for a team's post) is notified of each reply. | 6 |
| Rankings | City-scoped team and player rankings, weighted by opposition strength ([how](#rankings)). | 6 |
| Directory | Grounds, umpires and scorers by city, added by players. | 6 |
| Team insights | For team admins: win record batting first, chasing and after the toss, run rate and wickets by phase, dismissal mix, top performers. Free until an organiser plan is priced. | 6 |
| Stream overlay | Score overlay feed for OBS / Larix livestreams. No video hosting. | 6 |
| Wagon wheel | On by default; after runs off the bat, a no-ball's included, the scorer picks where the ball went from a sheet, or skips it. Closing the sheet still scores the runs. The field no longer sits above the run pad ([spec](phase-7.md#71-wagon-wheel-first)). | 7 |
| Share studio | Every shareable picture in one sheet, with templates: transparent Strava-style overlays plus opaque cards, in 9:16 or 1:1 ([spec](phase-7.md#72-share-studio-and-overlays)). | 7 |
| Posters | Fixtures, bracket, result, scorecard, points table, squad, player of the match and tournament announcement, with 2–4 templates each ([spec](phase-7.md#73-posters)). | 7 |
| Player auction | A purse for each team and players sold one at a time, either in a hall (one device on a big screen) or online (owners bid from their own phones) ([spec](phase-7.md#74-player-auction)). | 7 |
| Themes | Cricket-inspired themes (Red Ball, Floodlights, Gully, Scoreboard, and Crease as Classic), picked in settings and in the share studio ([spec](phase-8.md)). | 8 |

## MVP points

One formula ranks everyone in a match, from its deliveries (`MvpPoints` in `core`). The top scorer is player of the match. The highest total across a tournament is player of the tournament once it has a champion; until then that player is shown as the MVP leader so far.

- **Batting:** 1 per run, +1 per four, +2 per six, +10 for a fifty or +25 for a hundred. From 10 balls faced, add (strike rate − 100) ÷ 10, kept between −5 and +10.
- **Bowling:** 20 per wicket, 4 per maiden, +5 for three wickets or +15 for five. From 2 overs bowled, add (6 − economy) × 2, kept between −10 and +10.
- **Fielding:** 8 per catch, 10 per run out or stumping.

## Rankings

Computed when asked for, from completed matches (`Rankings` in `core`).

- **Teams:** Elo over every completed match between two saved teams, oldest first. Everyone starts at 1000, K is 32, a tie counts as half a win. A city's table lists its own teams, but their ratings include matches against visiting sides.
- **Players:** the sum of a player's MVP points, each match multiplied by the opposing team's rating ÷ 1000. Against a side that isn't a saved team the multiplier is 1.

## Cricket vocabulary the app supports

- **Match types:** limited overs, test, the Hundred, pair cricket, box cricket. Pair and box come after Phase 1.
- **Ball types:** leather, tennis, other.
- **Pitch types:** rough, cement, turf, astroturf, matting.
- **Extras:** wide, no-ball, bye, leg bye, penalty run.
- **Wickets:** bowled, caught, caught behind, caught and bowled, LBW, stumped, run out, hit wicket, hit ball twice, handled ball, obstructing the field, timed out, retired, retired hurt.
- **Player status in a match:** yet to play, playing, played, injured, substitute, suspended, withdrawn.
- **Player roles:** opening, top-order, middle-order and lower-order batter, wicketkeeper, wicketkeeper-batter, bowler, all-rounder.
- **Bowling styles:** right-arm fast, right-arm medium, left-arm fast, left-arm medium, slow left-arm orthodox, slow left-arm chinaman, right-arm off break, right-arm leg break.
- **Match stage:** round, quarterfinal, semifinal, final.
- **Tournament types (minimum teams):** knockout (2), mini robin (3), box league (4), double out (4), best of three (2), custom (2).
