<div align="center">

<img src="assets/branding/PowerArena-Wordmark.svg" alt="PowerArena" width="520" />

# PowerArena

**Make your game room feel like an esports arena.**

LAN-first, cinematic match atmosphere for Counter-Strike 2 — part of the Power ecosystem.

`0.14.2` standalone native Fire TV · Java · optional legacy web receiver

</div>

[Official monogram (SVG)](assets/branding/PowerArena-Monogram.svg) · [Official wordmark (SVG)](assets/branding/PowerArena-Wordmark.svg)

## Standalone Fire TV (0.14.2)

PowerArena turns a spare TV into a dedicated ambient match display: a large score, animated CT/T atmospheres, buy phase, round and match results, halftime, completed-round player cards, and MVP spotlights when an incremental MVP can be established. It is deliberately **not a tactical companion**.

**No Docker, server, Windows companion, Home Assistant integration or WLED changes are required for the native APK.**

```text
CS2 primary PC   ── authenticated GSI ──┐
                                       ├── Fire TV: PowerArena APK
CS2 secondary PC ── authenticated GSI ──┘    receiver + native display
```

1. Download the signed 0.14.2 APK from [Releases](https://github.com/The-Power-0/PowerArena/releases) and sideload with `adb install -r PowerArena-v0.14.2.apk`.
2. Open PowerArena. Enter each player's 17-digit SteamID64 and name. Primary drives the match. Enable the secondary card only if both players always play on the same team in the same match. Select **Save / config links**.
3. On each gaming PC, open the temporary setup URL displayed on the TV in a browser. Download the corresponding primary or secondary configuration. Copy `gamestate_integration_powerarena.cfg` to CS2's `game\csgo\cfg\` folder (Steam → CS2 → Properties → Installed Files → Browse). Leave all other GSI files alone.
4. Select **Start arena**. Restart CS2 on both PCs. Test in a private match. Keep the app open; it listens only in the foreground. Press Select to open settings and see feed status or try Demo. Low-power mode targets 20 FPS.
5. Reserve the Fire TV's LAN address in your router; if its IP changes, download fresh configs. If upgrading from 0.2.0, replace only the old **PowerArena** config on each PC. No old Docker receiver is needed. Reset pairing tokens in the TV settings only if needed; this invalidates both old configs.

The receiver listens on the Fire TV's detected private IPv4 address, port 8787. It accepts bounded authenticated HTTP POSTs and exposes config downloads only while the settings screen is open, protected by a temporary randomly generated URL. GSI and setup use cleartext HTTP on a trusted LAN, not the internet. Do not port-forward, expose or reverse-proxy the receiver. Two distinct configured SteamIDs and tokens are required. No raw state endpoint, input control, screen capture, game memory access, or raw-data persistence.

The dedicated signing key allows in-place updates. Fire TV hardware and live CS2 validation are pending; competitive-platform approval is not implied.

## Test all animations without CS2 (0.4.0)

1. Set up the app and download the normal PowerArena GSI file on your PC as above.
2. On Fire TV, press Select, choose **PC animation test (simulated only)**, and confirm.
3. Download and double-click [PowerArena-Test.bat](https://github.com/The-Power-0/PowerArena/releases). It automatically finds the PowerArena-specific config using Steam's libraries; if needed, drag the config onto the BAT or enter its path. It never reads or changes other GSI files.
4. Type `help` to see commands, `auto` to walk through scenes, or manually send `score 8 7`, `round 16`, `side T`, `bomb_planted`, `bomb_defused`, `round_win`, `mvp 1`, `stats 1 18 9 5 2`, `replay`, etc. Use either PC's config to control the simulated view, including both fictional player cards.
5. Type `quit` to reset the simulated screen and close the console. Press Select on the TV and choose Start arena to resume genuine game state. The simulator cannot edit the real display while live mode is active; test mode ignores real GSI and does not persist across exiting the app.

Public bomb-event animations use only the existing round announcement field (`round.bomb`) when it indicates planted during a live round, or defused/exploded at completed round. No separate bomb subscription, location, exact timer, enemy data, or predictions are used. Actual CS2 compatibility of these events must still be tested.

## Animation laboratory (0.7.0)

Download `PowerArena-Lab.bat` from the release and double-click it on either configured Windows PC. It opens a native WinForms panel without external installs. Enable PC animation test on the TV first. The lab locates the existing dedicated GSI configuration, or browse for it. Control all scenes, scores, round, side, maps, both synthetic stat cards and MVP. Auto showcase walks every scene; Stress test sends up to four synthetic requests per second for 30 seconds and reports HTTP successes/failures and response times. It does not measure TV display latency. Leave test mode on the TV to resume live game data.

In TV settings select Auto, 20, 30 or 60 FPS, visual intensity, and an optional diagnostics overlay. Auto starts at 30 and adapts with hysteresis using measured CPU drawing time and frame cadence. Actual delivered FPS may differ from the target; use the diagnostics overlay to test on your hardware.

## Event engine, match timeline and loadouts (0.11.0)

Accepted packets immediately notify the display with bounded coalescing; a low-frequency watchdog handles stale state and reconnects. The round timeline records public CT/T history with gray unknown rounds, and own primary/secondary weapon names are sampled exclusively during the buy phase. To enable both optional subscriptions re-download the dedicated PowerArena cfg from the TV setup page and restart CS2. Existing configs still support the prior scoreboard and stats. The Lab includes loadout selectors and a complete synthetic match. No live ammunition, enemy or spectated-player gear, or other GSI files are used.

## Verified player stats recovery (0.8.3)

Completed-round own stats are captured at a round result or during the following verified buy phase. Missing counters show dashes, and the optional same-match secondary card is matched against public score and own side rather than requiring identical phase/round index. No live or watched-player stats are displayed. Diagnostic reports show counter availability without values.

## Independent scoreboard and receiver diagnostics (0.8.2)

Authenticated public match scores are independent of the player and round blocks. Incomplete or stale feeds retain a clearly labeled last-known score for a maximum of 90 seconds since the last valid public score. Explicit menus clear it. If needed, select Settings on the TV, open the temporary setup page on a PC, and copy Receiver diagnostics (sanitized). This report is bounded, in memory only, with no tokens, IDs, raw payloads or player details.

## Spectator scoreboard continuity (0.8.1)

When both players are dead, the native app retains a neutral scoreboard instead of awaiting match, provided the authenticated primary remains in a previously verified match with valid public scores and playing/spectating activity. No changes to GSI files are needed. Test the spectator scene from the Lab dropdown or CLI.

## Cinematic Engine 2.0 (0.8.0)

Continuous light ribbons, perimeter motion, map crossfades and subtle camera drift give the arena more depth. Redesigned score panels keep information anchored while actual scores animate; celebration intensity scales with the existing observed hype events. The receiver, GSI files and lab controls are unchanged. Low effects / 20 FPS bounds rendering work. Try the lab showcase at 30 FPS / High, then compare diagnostics against 0.7.0 on your Fire TV.

## Legacy 0.1.0 web / 0.2.0 server-connected client

The original Python receiver and web display remain available for existing deployments and HDMI browser usage. The following sections describe that **optional legacy** workflow, not the standalone 0.3.0 APK.

## Preview without a game or credentials

Requires Python 3.10+ and a browser. No pip dependencies.

```sh
python3 tools/preview.py
```

Open **http://127.0.0.1:8787/?demo=1** on the same computer. Click scenes to preview animations. Press F or the fullscreen button. Demo is browser-local and clearly marked; it never changes the live receiver's state.

## Install on the server (Ubuntu + Docker Compose)

### 1. Generate separate PowerArena configurations

Download or clone the project to your server. Python 3.10+ is required for setup, not a PC agent.

```sh
git clone https://github.com/The-Power-0/PowerArena.git
cd PowerArena
python3 -m powerarena init \
  --server-url http://192.168.1.10:8787 \
  --names "Player One" "Player Two" \
  --steamids PRIMARY_STEAMID64 SECONDARY_STEAMID64 \
  --shared-match
```

Replace the example address with your Ubuntu server's LAN IP and the two placeholders with the individual 17-digit numeric SteamID64 values. Names are display labels. The first listed player is the primary. Omit `--shared-match` to disable the secondary card's statistics. Use your own Steam profile's account data or a verified SteamID64 lookup. Do not use a friend code or password.

This creates three new files without overwriting anything:

- `config/arena.json` — the receiver's private configuration and generated tokens.
- `config/primary/gamestate_integration_powerarena.cfg` — primary PC only.
- `config/secondary/gamestate_integration_powerarena.cfg` — secondary PC only.

Keep all three files private. Each GSI configuration contains a unique token. Generated config is ignored by Git and excluded from Docker images.

### 2. Start the independent container

In the same folder, run (replace the IP with the same server LAN address):

```sh
printf 'POWERARENA_BIND=%s\nPOWERARENA_UID=%s\nPOWERARENA_GID=%s\n' \
  192.168.1.10 "$(id -u)" "$(id -g)" > .env
docker compose up -d --build
docker compose ps
curl http://192.168.1.10:8787/health
```

Use a new, dedicated folder; do not overwrite an existing `.env` from another project. The binding defaults to localhost if omitted, intentionally. Do not forward this port, expose it publicly, set up UPnP, or reverse-proxy it to the internet. The display API is read-only but unauthenticated on your trusted LAN; GSI tokens are sent over local HTTP. Use a private network or configure HTTPS with a valid certificate if needed. Check that TCP 8787 is unused and accessible only on your trusted LAN.

Alternatively run directly from the source folder without Docker:

```sh
python3 -m powerarena serve --host 192.168.1.10 --port 8787
```

### 3. Add one file on each gaming PC

In Steam, open CS2's Properties → Installed Files → Browse. Navigate to:

```text
game\csgo\cfg\
```

Copy the correct player's generated `gamestate_integration_powerarena.cfg` there. It is a **new** file, independent of all other `gamestate_integration_*.cfg` files. Never replace or delete the configuration for existing lighting.

Restart CS2 on both PCs. Validate in a private/practice game before trying matchmaking. If an existing integration stops working, remove only the PowerArena file and restart CS2; report the conflict before proceeding.

### 4. Open the TV display

- Fire TV Stick: open the server URL in Amazon Silk if available, and use the browser's full-screen/TV viewing mode where supported. The web display does not require an Android app.
- PC HDMI: use Windows Extend (not Duplicate), open the server URL, move the browser to the TV, and press F11 or F.
- From either device, append `/?demo=1` to test animations before a match. Return to `/` for actual gameplay.

PowerArena renders on the viewing device. Fire TV is the intended eventual host; HDMI is a convenient fallback and uses a small amount of PC rendering capacity. The display uses one internally capped 960×540 canvas and targets a maximum 30 FPS, with responsive text rendered separately. Actual Fire TV Stick Lite performance and browser feature compatibility are not validated yet.

## Competitive-conservative behavior

PowerArena subscribes only to provider, map, round, player identity and own match stats. The server explicitly projects known fields into its output schema rather than forwarding GSI JSON.

| Data | Policy in 0.1.0 |
| --- | --- |
| Map, score, broad phase, own side | Primary source only |
| Completed-round kills/deaths/assists/MVP totals | Own identity only, sampled at round end |
| Secondary completed-round totals | Explicit shared-match opt-in; matching completed-round/side checks |
| Live individual statistics | Not retained or displayed |
| Spectated players, enemy data, positions, weapons, health, grenades, bomb state/timers, exact phase timing | Not requested or projected |
| Inputs, recommendations, alerts, sound cues | Never |
| Persistent raw payloads or access logs | None |

For the native APK 0.8.2, valid public scores from the authenticated primary remain available even when player identity, activity or round information is unavailable. No watched-player details, own-side attribution, stats, MVP, objective events or hype are exposed. Incomplete or stale data is explicitly marked and expires after 90 seconds from the last confirmed score; explicit menus clear it. The legacy receiver retains its original stricter behavior. Stats may be missing if no completed-round report is received. GSI is not proof of league permission: verify the external-display policy of FACEIT, tournaments and other competitive platforms before using PowerArena there. Leave it off if there is uncertainty.

The default is conservative; there is no tactical/unrestricted mode.

## Local API

- `GET /health`: container liveness.
- `GET /api/v1/state`: only the sanitized display state. `scene_id` increments on scene changes; the browser polls every 750 ms.
- `POST /gsi/primary`, `POST /gsi/secondary`: authenticated GSI ingestion.

No raw endpoint, public control interface, or commands to other devices.

## Stop or roll back

```sh
docker compose down
```

Remove **only** `gamestate_integration_powerarena.cfg` from each CS2 cfg folder; restart the game. Existing GSI, HASS.Agent, WLED and Home Assistant are untouched.

## Development

```sh
python3 -m unittest discover -s tests -v
node --check powerarena/web/app.js
```

### Roadmap

- **0.1.0:** standalone receiver, conservative projection, TV web display, synthetic demo, Docker and tests.
- **0.2.0:** native Fire TV client, local connection setup and automatic reconnect; Fire Stick Lite profiling pending.
- **0.3.0:** self-contained native GSI receiver and direct PC config downloads.
- **Later:** richer cinematic scenes and map atmosphere with original graphics; keep existing room lighting independent.
- **Later:** optional TV-launch coordination and post-match session history, subject to approval. No changes to existing CS2/HASS.Agent/WLED setup.

This is an independent project, not affiliated with Valve or FACEIT.

## Legacy native Android / Fire TV client (0.2.0)

The optional native APK uses the existing 0.1.0 receiver; **no server update is required**. It is built from Java with Android Canvas (no WebView, native libraries or external runtime dependencies). Target devices include Fire TV Stick Lite running Android-compatible Fire OS 7, with minimum Android API 23. Actual device performance remains to be tested.

1. Download the signed APK from the 0.2.0 release (once published); install with ADB using the device's authorized debugging connection:
   `adb install -r PowerArena-v0.2.0.apk`.
2. Launch PowerArena from PowerLauncher or the Fire TV app list. Enter the server's private IPv4 address and port, e.g. `192.168.1.10:8787`.
3. Select **Connect / save**. The app automatically reconnects when the server becomes available; stale data is cleared when a request fails. Select opens settings; Back exits the display.
4. Select **Demo mode** to try scenes without a server. Left/right cycles scenes; the demo also advances automatically.
5. For lower device load, enable low-power mode (20 FPS, reduced effects). Normal mode targets up to 30 FPS.

The client reads only the existing filtered display endpoint, never raw GSI. It accepts private IPv4 HTTP endpoints only; keep the service LAN-only. It neither changes lighting nor controls game inputs.

### Developer release signing

The public CI workflow builds a temporary debug APK for verification, **not** an official release. The release workflow requires a unique persistent key in the encrypted repository secret `POWERARENA_RELEASE_SIGNING`. Run `bash scripts/setup-signing.sh` once on a trusted machine with Java (keytool), Python 3 and authenticated GitHub CLI. The script preserves a local private backup, refuses to replace an existing GitHub secret, and never prints the secret. Then dispatch the signed release workflow:
```sh
gh workflow run android-release.yml --repo The-Power-0/PowerArena --ref main
```
Keep the private signing backup safe to enable future in-place updates. Do not install the debug APK if you intend to update it with the official signed version without uninstalling first.


## Sound Studio v2 (0.14.0)

Open the standalone [SoundPack v2 generator](tools/PowerArena-SoundPack.html) locally in Chrome or Edge. Select the entire organized folder containing manifest.json, events, voices and pending, confirm rights and generate a v2 .powerpack. Open Settings on Fire TV, visit its temporary setup URL, select Sound Studio and import. V1 packs are not supported. The app includes no bundled game audio or game media.

Faction-specific shuffled voice pools, preferred agents, three volume controls, local loudness analysis, playback priorities, clip search and preview, and 128 MiB streamed uploads. Pending non-GSI cues are preview-only. See [the v2 format and playback policy](docs/SOUND_STUDIO_V2.md).

## Broadcast Match Engine (0.13.0)

PowerArena now separates GSI ingress, authenticated public match state, completed-round player cards, production cues and rendering. Confirmed events control the lower-third graphics and the existing Sound Studio. The scoreboard remembers verified history during missing player views and labels last-verified personal statistics by completed round. It suppresses out-of-order rollbacks and historical celebration replay.

Open the existing temporary TV Settings URL and select **GSI Event Laboratory** for the sanitized receiver report. See [the production engine research, reliability matrix and architecture](docs/BROADCAST_ENGINE.md). Actual Fire TV and two-PC live matchmaking validation are still required.

## License and attribution

The copyrightable project-authored software contributions are offered under [GPL-3.0-only](LICENSE). Third-party materials retain their own terms. See [NOTICE](NOTICE), [third-party notices](THIRD_PARTY_NOTICES.md), [asset provenance](ASSET_PROVENANCE.md), [project identity](TRADEMARKS.md), and [contribution guidance](CONTRIBUTING.md). This license does not grant rights to the games, their assets, third-party trademarks or material the project does not own. See the [family licensing policy](https://github.com/The-Power-0/The-Power-0/blob/main/LICENSING.md).

Future signed release assets will include the license and provenance notices alongside the APK; obtain exact corresponding source from the release tag. Keep these notices with redistributed binaries, and review the actual release package for third-party licensing obligations.
