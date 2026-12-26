# PowerArena 0.11.0 — Event Engine, Match Timeline & Loadout Showcase

Combined update over 0.8.3.

- Accepted authenticated packets schedule a coalesced main-thread delivery immediately. Identical presentations are deduplicated; a one-second expiry/recovery watchdog remains and network checks happen every five seconds. Bursts can skip intermediate visual frames, but round history is recorded at ingress.
- Public CT/T round timeline uses observed score changes and the optional map round-wins history. Unknown or missed rounds are gray, never fabricated. Resets on match changes, warmup or explicit menus; no persistent history yet.
- Own-primary/secondary weapon names are captured only during verified freeze/buy phase, retained through the corresponding round, hidden on stale/spectator views and never updated from live equipment, ammo, utility or watched-player data. The optional secondary still requires the existing shared-match opt-in. Original abstract slot glyphs, no copied game assets.
- Lab adds separate simulated primary/secondary loadouts and a full-match sequence. Existing test clients still work.
- Existing GSI configurations continue working for scores and stats. For loadouts and authoritative history, re-download each PC’s PowerArena configuration from the temporary TV setup page; it adds player_weapons and map_round_wins and changes buffer/throttle to 100/200 ms. Restart CS2, not other services. Pairing tokens unchanged.
- Existing 0.8.3 death/respawn stat recovery, stale scoreboard, local-only reception and signing retained.

Automated tests cover timeline gaps/reset/public-history backfill, spectator projection, own buy-phase weapon filtering, HTTP notifications and previous receiver behavior. Real CS2 payload compatibility, 100/200 ms performance and TV layout still need hardware validation.
