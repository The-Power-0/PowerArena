# Sound Studio v2
The 0.14.0 APK accepts the directory format created by the desktop organizer:
`manifest.json`, `events/<event>/<event>.<ext>`, `voices/round_start/<ct|t>/<agent>/round_start_<NN>.<ext>`, and `pending/<event>/<event>.<ext>`.
Event pools can also use numbered filenames `<event>_01.<ext>`. Original bytes are preserved; the generator optionally stores playback gain after local Web Audio analysis. The supplied manifest must contain format "PowerArena Sound Studio", schema_version 2, total_clips and clips with path, event, category, team, agent, bytes and sha256. The pack is a ZIP with manifest.json first, followed by exactly those paths. 512 clips, 8 MiB per file, 128 MiB on wire and expanded clip bytes. The receiver validates the manifest and hashes before replacement. No private audio is checked into this repository or shipped.

## Workflow
1. Download and open PowerArena-SoundPack.html locally in Chrome or Edge.
2. Choose the entire organized Sound Studio v2 directory. Confirm rights. Generate .powerpack, optionally analyze gain.
3. Open TV Settings, visit the temporary setup URL, choose Sound Studio and import. Old v1 packs cannot be imported.
4. Search the installed library and preview individual clips on TV. Set independent volumes and preferred CT/T agent or all agents, save, then Start Arena.

## Playback policy
Round start uses the verified primary faction, falls back to a neutral round_start event only if installed, never a guessed faction. CT/T round wins use the respective announcer, with verified personal round UI fallback when missing. A confirmed objective terminal cue can be followed by the round result if the result remains fresh (5 seconds). MVP or match final preempts lower-priority audio; match final uses distinct outcome-specific clips if present, otherwise the neutral match_final clip, with no second neutral replay on late personal verification. Verified side changes and regulation round 12 in standard competitive/premier receive dedicated cues. Player milestone audio uses confirmed adjacent completed-round counters. All clip playback is capped at 15 seconds; serialized single-channel playback is deliberate on low-end Fire TV. No attacker/player state or observer-only data is inferred. Pending match_found, match_accepted, rank_reveal and exact countdown clips are preview-only until a reliable source exists.

## Validation
Browser synthetic 240-clip fixture; native tests for manifest, integrity, shuffled rotation, per-agent preference, pending isolation, verified faction routing and rollback. Actual device performance and synchronized playback still need testing.
