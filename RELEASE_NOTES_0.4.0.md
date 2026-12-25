## Cinematic Arena + Windows test console

- Advanced native Canvas renderer: split CT/T arena lighting, moving light ribbons, layered depth, score transitions, round progress, scene-specific accent colors, animated event lockups, and result/MVP celebration particles.
- Warmup, buy phase, live round, public round bomb announcements, defuse, explosion, round win/loss, halftime, match win/loss/draw. Live objective events use only the round's announced status; no separate bomb feed, location, countdown, carrier, health, enemy state, or other tactical information.
- **PowerArena-Test.bat**: self-contained Windows PowerShell console. Finds the existing PowerArena GSI config in CS2's Steam library (or accepts a path), reads its private endpoint and token, and sends authenticated synthetic scenes. No game launch, installs, or config edits.
- Explicit **PC animation test** mode on the TV isolates the simulator; real GSI is ignored in test mode, and simulated requests are rejected in live mode. Press Select to leave test mode. Demo mode remains available without configured PCs.
- Use `help`, `auto`, `score 8 7`, `round 16`, `side T`, `bomb_planted`, `mvp 1`, `stats 1 18 9 5 2`, `replay`, etc.
- Same package, signing key, direct receiver and existing GSI config. No changes to WLED, HASS.Agent or Home Assistant.

Preview release. The native tests and Windows BAT self-test run in CI; actual Fire TV rendering, performance, and live CS2 GSI behavior still need hardware verification. Keep all traffic on your trusted private LAN.
