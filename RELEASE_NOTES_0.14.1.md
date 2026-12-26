# PowerArena 0.14.1 — Spectator MVP Fix

- Completed-round MVP evidence is no longer gated on the primary having an own-player view.
- Same-match, same-score secondary own-player samples can trigger MVP while the primary is spectating, in either packet arrival order.
- Exact configured identity at a completed boundary is accepted even with a spectating activity value. Paired teammate observations can confirm an exact single MVP increment from a contiguous verified baseline, with recent matching own-team anchors. Unrelated, opposing, stale, unmatched, live-only, or ambiguous evidence is ignored. Watched statistics never become personal stat cards or loadouts.
- Personal MVP cue and anthem retain once-per-round deduplication. If neither feed exposes the recipient's counter before buy time, the existing verified freeze-time fallback remains; GSI cannot synthesize unavailable data.
- New spectator and out-of-order arrival regression tests. Existing Sound Studio v2 pack and GSI configuration remain compatible. Actual competitive match timing still needs hardware validation.
