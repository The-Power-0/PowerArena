## Standalone Fire TV preview — no Docker or PC companion

- The native Fire TV app now hosts the authenticated GSI receiver itself on its private IPv4 address, TCP 8787.
- Enter two SteamID64 values and optional display names in the TV settings, save, then open the displayed temporary setup URL on each PC to download its separate GSI config.
- Config downloads are only enabled while the settings screen is open. Each PC has a separate random token; no raw GSI state API is exposed.
- The receiver accepts only allowed game-state fields, own identity and completed-round cards; the primary drives the display. Secondary cards are opt-in for teammates in the same match.
- Native Canvas, demo mode, low-power mode, stale feed handling and dedicated release signing are preserved. The listener stops whenever the app leaves the foreground.
- No Home Assistant, WLED, HASS.Agent or existing GSI settings are modified.

Keep the Fire TV on a reserved LAN IP and the app open during play. HTTP on a trusted private LAN only; never port-forward TCP 8787. Actual Fire TV and CS2 testing is still required. No competitive-platform approval is implied. Upgrading from 0.2.0 requires new PowerArena GSI configs pointing to the Fire TV instead of the old receiver.
