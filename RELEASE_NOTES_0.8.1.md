# PowerArena 0.8.1 — Spectator Scoreboard Continuity

Fix for the display falling back to Awaiting Match while the configured primary is dead and watching another player.

- Continue to show only the authenticated primary's public map and CT/T scores during an already verified match when player identity is unavailable or different and activity is playing/spectating.
- Neutral scoreboard shows rounds played, without team attribution, watched-player statistics, MVP, objective events, or hype predictions.
- Restore normal display on verified own-player data. Reset individual stats/milestones on the identity transition to avoid accidental attribution.
- Still fail closed on menus, missing match information, new/reset matches or expired feeds. Secondary cannot take control of the match.
- New simulated spectator scene in the Lab dropdown, automatic showcase and CLI.
- Existing GSI configs, signing key and rendering settings are unchanged. No WLED/Home Assistant changes.

Automated regression tests cover both-dead/spectated-player packets, restored own-player data, stale/menu/reset cases and synthetic scene safety. Real CS2 payload compatibility during death still needs confirmation on your hardware.
