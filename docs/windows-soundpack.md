# Windows SoundPack Studio

Compatible with PowerArena 0.12.0 and later. No APK update required.

1. Download the Windows SoundPack Studio workflow artifact and unzip it.
2. Open PowerArena settings on the Fire TV. Copy its temporary setup URL to the PC.
3. Run `PowerArena-SoundPack-Generator.exe`. The companion is unsigned in this initial build. It automatically displays the discovered CS2 installation, including additional Steam libraries, from the Windows registry and Steam installation metadata. Discovery does not read game asset archives or populate sound slots.
4. Choose authorized local audio files (MP3, WAV, OGG, FLAC, M4A) or individual loose Source 2 sound resources (`.vsnd_c`) you have permission to copy and convert.
5. For the latter, install the separately distributed [Source 2 Viewer CLI](https://s2v.app/ValveResourceFormat/guides/command-line) and select its executable. The utility runs S2V locally on the given loose resource and deletes temporary converted files after packaging. No game archive scanning or bundled game assets.
6. To auto-map a folder, name your authorized files after the event slots: `round_start`, `ct_win`, `t_win`, `bomb_planted`, `bomb_defused`, `bomb_exploded`, `match_win`, `match_loss`, `match_draw`, `mvp_primary`, `mvp_secondary`. The extension determines the format. Duplicate names require manual selection.
7. Confirm permission and select **Generate + upload** or **Generate pack**. The upload checks Sound Studio inventory before and after import. Only provided slots are replaced.
8. Preview on TV using Sound Studio and return to Arena mode.

The utility is local-only, with no downloads, telemetry, or archive harvesting. It accepts only the Fire TV's temporary private IPv4 setup URL on port 8787, and does not forward requests, follow redirects or save that capability URL. Existing APK limits are 8 MiB per slot and 32 MiB per pack; conversion preserves the exported audio format and does not normalize volume.

Developer: from the repository root, run `python tools/powerarena_soundpack.py` on a PC with Python 3.12 and Tk. Unit tests: `python -m unittest discover -s tools -p test_windows_soundpack.py -v`. The Windows workflow produces a portable EXE and SHA256SUMS.
