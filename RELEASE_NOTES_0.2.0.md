## Native Fire TV preview

- Native Android Canvas display, not a WebView. Designed for 720p/1080p and Fire TV Stick Lite.
- Local server address setup, persistent preferences, automatic reconnect, immersive fullscreen, keep-screen-on while active.
- Optional 20 FPS low-power mode; default rendering targets up to 30 FPS.
- Remote-controlled demo scenes; select opens settings, left/right cycles demo scenes.
- Compatible with the PowerArena 0.1.0 server and its conservative state API. No changes to Home Assistant, WLED, existing GSI configurations or HASS.Agent.
- Universal Java-only APK; no architecture-specific native libraries.

Install the signed APK with ADB, open PowerArena and enter the private server address (for example, 192.168.1.10:8787). Demo does not require a server. Test on actual Fire TV hardware and a private CS2 match before competitive usage; platform approval is not implied.
