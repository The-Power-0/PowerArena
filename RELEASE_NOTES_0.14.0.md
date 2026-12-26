# PowerArena 0.14.0 — Sound Studio v2

- Folder-based offline SoundPack generator (choose your organized directory containing manifest.json, events, voices, pending). Validates SHA-256 and clip sizes, optionally analyzes playback gain locally, and builds a manifest-first v2 pack. No game assets included.
- Up to 512 clips, 8 MiB per clip, 128 MiB per pack. Streaming upload to private app storage, content validation, staged activation and recovery. V1 packs are not supported; import a new pack.
- Verified faction round-start shuffle bags, no immediate repeat when there is more than one candidate, optional preferred CT/T agent, separate announcer/agent/MVP volume controls, clip search/preview, clear library.
- Priority-aware single-channel audio, short objective/result sequencing, MVP and final preemption. Verified side switches, regulation half cue, neutral final fallback and verified milestone cues. Pending matchmaking/rank/countdown clips can be previewed but are not triggered without reliable data.
- No automatic game-file extraction, public audio distribution, or game-state changes. No asset files are included in the APK or release.
- Open the standalone HTML generator locally in Chrome/Edge, select the folder, generate pack, then import through the TV's temporary setup URL.
- Live Fire TV playback and matchmaking acceptance remain necessary. Audio is serialized (not simultaneous multichannel ducking), and individual clip playback is capped at 15 seconds.
