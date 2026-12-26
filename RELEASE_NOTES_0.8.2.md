# PowerArena 0.8.2 — Independent Scoreboard and Receiver Diagnostics

The 0.8.1 identity fallback was insufficient during real CS2 play. This release separates authenticated public scoreboard projection from player identity and activity entirely.

- Valid public map and score fields from the authenticated primary continue to render even if the player or round block is absent, including when the app starts during a death.
- Missing map mode/phase may reuse recent metadata only for the same map, without fabricating score values. Explicit menu packets clear the display.
- If current public score data is incomplete or the feed goes stale, show a clearly marked LAST KNOWN SCORE for up to 90 seconds from the last valid score; never show old player stats, objective cues or hype. There is no secondary takeover.
- A short in-memory receiver diagnostic report is available through the temporary setup URL (Select on TV, then Receiver diagnostics). Only fixed reason codes, field presence and freshness — no raw payloads, Steam IDs, tokens, map names, scores or tactical data. The setup key is still required.
- New stale_score Lab scene. Existing GSI files, pairing and signing remain unchanged.

Tests model missing player, missing round, incomplete map metadata, silent feeds, menu clearing, recovery and diagnostics redaction. The real death-time payload is still unverified; if this does not solve the observed behavior, collect the sanitized report immediately after reproducing it.
