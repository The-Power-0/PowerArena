## Animation laboratory and adaptive rendering

- Self-contained Windows **PowerArena-Lab.bat** WinForms control panel: direct authenticated test connection, all scene buttons, score and round controls, side/map selection, both player stats, MVP, replay, automated showcase, and 30-second bounded receiver stress test. HTTP response latency and success/failure feedback are shown; they are not TV render latency measurements.
- Existing command-line BAT remains available. Both read only the dedicated PowerArena config; explicit TV test mode isolates simulated data from genuine play.
- TV rendering settings: Auto adaptive (starts at 30, can move between 20/30/60 based on measured CPU draw time and observed frame interval), fixed 20/30/60 FPS targets, Low/Balanced/High effects, and optional measured FPS/target/CPU draw overlay. Actual GPU rendering and supported display refresh on particular Fire TV models still require testing.
- Preserves dedicated signature, player pairing, direct LAN receiver, all 0.5/0.6 scenes, map atmospheres and no external server. No change to CS2 configs or existing WLED/HASS.Agent/Home Assistant settings.
- Preview; real Fire TV and interactive end-to-end LAN validation pending.
