# PowerArena 0.8.3 — Verified Player Stats Recovery

Fix for missing player cards in real CS2 matches.

- Capture authenticated own-player match stats at a completed round or during the following buy/freeze phase before gameplay resumes (after at least one completed round).
- No longer require the unused match_stats.score field; independent missing kill/death/assist/MVP counters display a dash instead of fabricated zeros.
- Match captured cards against map, mode, public scores and verified side, allowing the normal one-round index difference across result/buy phase packets. Late secondary samples can arrive before primary respawn.
- No watched-player data or live individual-stat updates are captured. Neutral/stale scoreboard views stay score-only. The secondary card still requires same-team/shared-match opt-in.
- Show named placeholders when verified stats are unavailable instead of hiding the cards.
- Sanitized diagnostics include own counter availability and boundary-sample capture status.
- Existing GSI files, pairing, signing, WLED and Home Assistant configuration unchanged.

Automated tests cover both players dying, freeze-time recovery, missing optional fields, out-of-phase packets and rejecting watched-player stats. Live-game player stats still require validation.
