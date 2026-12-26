# PowerArena production engine — 0.13.0

## Research and limits

CS2's client GSI is a sampled JSON state feed, not the demo event stream or an omniscient broadcast feed. The ordinary player subscriptions include map, round, map round outcomes, own player ID, own match statistics and own weapons. All-player statistics, position, grenade and phase countdown subscriptions are generally observer-only. Current player identity may change when dead and watching another player; provider identity identifies the configured PC/account, not the watched player. Existing pairing and own-player validation remains required.

References (community implementation documentation is not a guarantee of live official matchmaking behavior):

- https://github.com/st0nie/gsi-cs2-rs/blob/main/gsi_cfg/gamestate_integration_fast.cfg — player/observer subscription separation.
- https://github.com/JoshuaJKrueger/cs2_gsi/blob/master/gamestate_integration_example.cfg — HTTP GSI full reports, optional blocks, buffer, throttle, deltas.
- https://github.com/Counter-Strike-HUD/gsi-documentation/blob/main/STRUCTURE.md — map score/history, winner and reason examples.
- https://github.com/antonpup/CounterStrike2GSI/blob/master/CounterStrike2GSI/GameState.cs — own versus observed player semantics.
- https://store.steampowered.com/news/posts/?appgroupname=Valve&appids=730&enddate=1693525967&feed=steam_community_announcements — Valve MR12 / overtime announcement. Exact rules can vary by queue, server and future updates; the HUD says REGULATION POINT or POST-REGULATION rather than guessing overtime win targets.

## Architecture

1. DirectServer authenticates bounded slot-specific requests, and serializes the accepted updates. The player feed does not subscribe to spectator-only payloads.
2. DirectEngine validates provider and player identities, allows only public map scores/history and selected own-player fields, rejects regressing packets, and holds an explicitly stale score for up to 90 seconds. Same-map zero-score restart without a warmup needs two verified freeze reports.
3. MatchTimeline records known winners by round and optional recognized public result reasons. Missing rounds remain unknown. When watching another player, only the public map history is used for the result.
4. CompletedLedger tracks adjacent completed-round statistics per paired account. A delayed partial sample enriches that round without replacing known counters with missing fields; only contiguous verifiable counter increments generate individual milestones. The secondary remains opt-in and must agree on map, mode, score, round and own team while primary identity is verified. Historical verified stats can remain visible (labeled by sample round) during spectator-looking updates; no watched-player stats are used.
5. MatchDirector produces stable semantic cues at ingress, deduplicates across duplicate packets, suppresses catch-up/reconnect cues, uses bounded pending outcome windows (6 s) and MVP windows (12 s), and prioritizes match final > MVP > milestones > ordinary round result > objective > round start. Late public history can confirm a recent result, not replay old rounds. The winner is neutral CT/T unless verified personal-side context exists. Initial join at a nonzero score is a baseline, not a historical event playback.
6. BroadcastFrame carries an immutable presentation snapshot and one expiring prioritized cue. The renderer draws a continuous scoreboard, round-history strip, original cinematic lower third, full-width map/MVP/final hero reveals, gold milestone treatment and historical player cards. Audio chooses the highest-priority installed cue per accepted update through the existing private Sound Studio. Native canvas effects remain bounded by the render governor. Simulated scenes use the same presentation layout without pretending they came from real GSI.

## Reliability matrix

| In ordinary active-player GSI | Strategy |
|---|---|
| Match score and map | Primary authenticated public map data; explicit stale indicator on gaps |
| Round outcome | Score increment + verified own winner or explicit public map history; no replay across missed rounds |
| Both players dead | Public scoreboard/history, retain only already-verified historical personal cards |
| Map intro | First verified warmup or zero-score freeze; not a matchmaking-queue signal |
| Round start | Verified own freeze → live transition on same completed score |
| Halftime/intermission | Explicit public phase, not a guessed clock |
| MVP | Adjacent own cumulative MVP count +1 at completed boundary, including late freeze recovery; ambiguous simultaneous candidates suppressed |
| Individual kill milestone | Verified adjacent cumulative completed-round delta ≥5, not an asserted ace/clutch |
| Objective | Allowlisted public round announcement; terminal result uses confirmed round/history |
| Match final | Explicit gameover; personal victory only with verified own side |
| Exact ticking timer, kill feed, true clutch, all ten live player states | Not implemented; no guessing, spectator subscriptions, memory reading, screen capture or interception |

The product does not infer opponents' state or use any hidden tactical information. No claim of tournament approval is made.

## Event Laboratory

With the TV's Settings screen open, use the temporary setup URL and choose GSI Event Laboratory. Export/copy the sanitized counts: accepted, own, public-score-only and boundary reports per slot, average/max interarrival gaps, ignored score regressions, observed production sessions, data gaps, conflict counts and event-type counts. No raw GSI, IDs, tokens, timestamps of gameplay, player names, weapon details or score values are in the report. The report is in-memory for the current receiver session; no background recording, uploads or persistent raw telemetry.

## Validation

Java tests exercise the ingress contract and directed synthetic sequences: same-second rollback, confirmed restart, spectator score continuity, public history while dead, late MVP on freeze, partial counters, opt-in secondary, ambiguity, reconnect, missing rounds, final result, cue expiration and priority. GitHub's native CI compiles the Fire TV APK, runs tests, checks SDK and Leanback entry point. Existing Windows simulator and offline SoundPack tests remain in the workflow.

Real two-PC matchmaking and rendering smoothness on actual Fire TV hardware remain acceptance steps; the fixtures model documented data, not captured live traffic.
