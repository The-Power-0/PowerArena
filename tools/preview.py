"""Local, synthetic preview. Does not expose GSI endpoints to the LAN."""
from pathlib import Path
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from powerarena.server import Server, handler_for
from powerarena.engine import Arena

def main():
    config = {"stale_seconds": 15, "shared_match": False, "players": [
        {"id": "primary", "name": "Player One", "steamid": "", "token": ""},
        {"id": "secondary", "name": "Player Two", "steamid": "", "token": ""},
    ]}
    # No valid provider or SteamID is accepted by the preview override.
    class Preview(Arena):
        def ingest(self, slot, raw):
            return False
    with Server(("127.0.0.1", 8787), handler_for(Preview(config))) as server:
        print("Open http://127.0.0.1:8787/?demo=1 (simulated scenes only)", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass

if __name__ == "__main__":
    main()
