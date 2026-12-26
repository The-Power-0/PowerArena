# PowerArena 0.12.0 — Sound Studio

* Local Fire TV sound library, accessible via the existing temporary Settings setup link.
* Upload a .powerpack or individual MP3, WAV, OGG, FLAC and M4A files.
* Preview on TV, replace or remove audio by event and toggle automatic match playback on the TV.
* Verified GSI round, bomb, match and per-player MVP events; duplicate suppression and playback priorities. Missing or unverifiable MVP events are not guessed.
* Offline browser-based SoundPack Generator: open the release HTML file on either PC, select audio you have permission to use, and generate a pack.
* No bundled audio, asset extraction, downloads, cloud services or changes to CS2. No additional server is required.

## Setup

1. Open PowerArena Settings on the TV.
2. Visit the displayed setup URL on your trusted LAN and click Sound Studio.
3. Use the standalone SoundPack Generator HTML or upload individual authorized files.
4. Preview audio and start the arena. Audio is capped at 15 seconds per event.

The setup URL is a temporary bearer credential sent over local HTTP; never forward the port or share the URL. Sound Studio is closed when leaving settings. This version uses existing conservative GSI verification; ace/clutch inference and beat-reactive animation are not included. Audio compatibility depends on the Fire TV's native decoders.
