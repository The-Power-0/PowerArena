"""New-file-only setup and validation. No existing CS2 or HA files are touched."""
from pathlib import Path
from urllib.parse import urlsplit
import json
import re
import secrets

from .engine import STEAM_RE, integer

DEFAULT_DIR = Path("config")
TOKEN_RE = re.compile(r"^[a-zA-Z0-9_-]{32,128}$")


def load_config(path):
    config = json.loads(Path(path).read_text(encoding="utf-8"))
    if not isinstance(config, dict):
        raise ValueError("Configuration must be a JSON object")
    players = config.get("players")
    if not isinstance(players, list) or len(players) != 2:
        raise ValueError("Exactly two players are required; first is primary")
    if not integer(config.get("stale_seconds"), 6, 120):
        raise ValueError("stale_seconds must be an integer between 6 and 120")
    if type(config.get("shared_match")) is not bool:
        raise ValueError("shared_match must be explicitly true or false")
    for p, expected in zip(players, ("primary", "secondary")):
        if not isinstance(p, dict) or p.get("id") != expected:
            raise ValueError("Player IDs must be primary, secondary in order")
        for key, pattern in (("steamid", STEAM_RE), ("token", TOKEN_RE)):
            if not isinstance(p.get(key), str) or not pattern.fullmatch(p[key]):
                raise ValueError(f"Invalid {expected} {key}")
        if not isinstance(p.get("name"), str) or not re.fullmatch(r"[\w .'-]{1,24}", p["name"]):
            raise ValueError("Player name must contain 1–24 letters/numbers/spaces")
    for key in ("steamid", "token"):
        if players[0][key] == players[1][key]:
            raise ValueError(f"Each player needs a distinct {key}")
    return config


def create_config(directory, url, names, steamids, shared_match=False):
    try:
        parsed = urlsplit(url)
        valid = (parsed.scheme in {"http", "https"} and bool(parsed.hostname)
                 and not parsed.username and not parsed.password and not parsed.query
                 and not parsed.fragment and parsed.path in {"", "/"}
                 and not any(c in url for c in '"\\\r\n ') and parsed.port is not None)
    except ValueError:
        valid = False
    if not valid:
        raise ValueError("Use a LAN URL with explicit port, e.g. http://10.0.0.27:8787")
    if len(set(steamids)) != 2 or any(not STEAM_RE.fullmatch(x) for x in steamids):
        raise ValueError("Supply two distinct 17-digit SteamID64 values")
    if any(not re.fullmatch(r"[\w .'-]{1,24}", name) for name in names):
        raise ValueError("Player names must contain 1–24 letters/numbers/spaces")
    directory = Path(directory)
    files = [directory / "arena.json"] + [
        directory / slot / "gamestate_integration_powerarena.cfg"
        for slot in ("primary", "secondary")]
    if any(f.exists() or f.is_symlink() for f in files):
        raise FileExistsError("Setup would overwrite an existing PowerArena config; choose a new directory")
    config = {"stale_seconds": 15, "shared_match": shared_match, "players": [
        {"id": slot, "name": name, "steamid": sid, "token": secrets.token_urlsafe(32)}
        for slot, name, sid in zip(("primary", "secondary"), names, steamids)]}
    directory.mkdir(parents=True, exist_ok=True)
    with files[0].open("x", encoding="utf-8") as f:
        json.dump(config, f, indent=2)
    files[0].chmod(0o600)
    for path, player in zip(files[1:], config["players"]):
        path.parent.mkdir(parents=True, exist_ok=True)
        with path.open("x", encoding="utf-8") as f:
            f.write(gsi_config(url.rstrip("/"), player))
        path.chmod(0o600)
    return files


def gsi_config(url, player):
    return f'''"PowerArena"
{{
    "uri" "{url}/gsi/{player['id']}"
    "timeout" "1.0"
    "buffer" "0.2"
    "throttle" "0.5"
    "heartbeat" "5.0"
    "auth"
    {{
        "token" "{player['token']}"
    }}
    "data"
    {{
        "provider" "1"
        "map" "1"
        "round" "1"
        "player_id" "1"
        "player_match_stats" "1"
    }}
}}
'''
