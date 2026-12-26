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


## Preparing an authorized Source 2 audio collection

Use this workflow only with audio material you have been given or otherwise have
permission to copy, convert and play on your PowerArena display. Permission to
install or play a game is not automatically permission to reuse its soundtrack,
music kits, or other embedded assets. Confirm the scope of permission for
third-party music independently of other sound effects.

1. Obtain the approved audio collection or Source 2 resources from the rights
   holder or your own project. Keep a copy of the permission or license.
2. Install [Source 2 Viewer](https://s2v.app/) separately. Open your approved
   local resource or source archive in the viewer. Only choose resources covered
   by your permission. Preview selected sounds to confirm their intended use.
3. For a selected authorized sound resource, use S2V's export option to
   convert the resource to a normal WAV or MP3 in a separate working folder.
   Alternatively, supply an authorized loose `.vsnd_c` file to SoundPack Studio
   and let the installed S2V CLI perform that conversion locally. Consult the
   [S2V documentation](https://s2v.app/ValveResourceFormat/guides/exporting-sounds.html)
   for its export controls.
4. Decide which approved clip belongs to each event. Copy the files into a
   separate folder and rename them using the supported event slot names below.
   For MVP music use approved personal selections; the two slots correspond to
   the two configured players.
5. Use **Auto-map folder** in SoundPack Studio to select the prepared folder.
   Confirm the files listed in the event slots, tick the permission checkbox,
   and choose **Generate pack** or **Generate + upload**.
6. Open Sound Studio on the Fire TV's temporary setup page to check each
   mapped event and preview playback. Returning to Arena mode closes setup.

No permission to export or use a particular game asset is implied by this
guide. PowerArena does not include game assets, an asset-index of protected
music, or a game-archive harvesting feature.

### Event naming reference

| Filename stem (add the appropriate audio extension) | Playback event |
| --- | --- |
| round_start | Start of a verified round |
| ct_win | Counter-Terrorist round result |
| t_win | Terrorist round result |
| bomb_planted | Bomb plant |
| bomb_defused | Bomb defuse |
| bomb_exploded | Bomb explosion |
| match_win | Match victory |
| match_loss | Match defeat |
| match_draw | Match draw |
| mvp_primary | Primary player's verified MVP |
| mvp_secondary | Secondary player's verified MVP |

Example: `round_start.wav`, `ct_win.mp3`, `mvp_primary.ogg`. Leave any
unneeded event empty. Missing slots are not deleted during import.

### Troubleshooting

- **CS2 detected, but no sounds populated:** Detection is informational;
  select the approved collection with Auto-map folder.
- **No event matches:** Ensure the filename stem exactly matches a slot
  above and that there is only one file per slot.
- **S2V conversion fails:** Check that the CLI executable is installed and
  the supplied loose audio resource is supported, or use a normal audio
  format from your authorized collection.
- **Upload fails:** Leave PowerArena in Settings mode, confirm the displayed
  setup URL, and ensure the PC and Fire TV are on the same trusted LAN.
- **File too large:** Trim or compress your authorized clip to fit the
  8 MiB per-file and 32 MiB total limits. PowerArena caps event playback
  at 15 seconds.
