"""Allowlisted, in-memory projection of local CS2 Game State Integration.

The primary feed owns the room scene. The secondary feed can contribute only
its own scoreboard snapshot at a matching completed-round boundary.
"""
from dataclasses import dataclass
from threading import RLock
from time import monotonic
import re

TEAM = {"CT", "T"}
MODES = {"competitive", "premier", "casual", "scrimcomp2v2", "wingman"}
MAP_PHASES = {"live", "intermission", "gameover", "warmup"}
ROUND_PHASES = {"freezetime", "live", "over"}
STAT_FIELDS = ("kills", "deaths", "assists", "mvps", "score")
MAP_RE = re.compile(r"^[a-zA-Z0-9_]{1,48}$")
STEAM_RE = re.compile(r"^[0-9]{17}$")


def obj(value):
    return value if isinstance(value, dict) else {}


def integer(value, lo=0, hi=9999):
    return type(value) is int and lo <= value <= hi


def enum(value, choices):
    return value if isinstance(value, str) and value in choices else None


@dataclass(frozen=True)
class Frame:
    map_name: str
    mode: str
    map_phase: str
    round_phase: str | None
    round_number: int
    ct: int
    t: int
    team: str
    winner: str | None
    # Completed-round only. Never contains live stats.
    stats: dict | None
    stamp: int

    @property
    def total(self):
        return self.ct + self.t

    @property
    def completed(self):
        return self.map_phase == "gameover" or (self.map_phase in {"live", "intermission"} and self.round_phase == "over")

    @property
    def key(self):
        return (self.map_name, self.mode, self.round_number, self.ct, self.t, self.team)

    @property
    def identity(self):
        return (self.map_name, self.mode)


def project(raw, steamid):
    """No passthrough fields, including previously/added, bomb, allplayers,
    player state/weapons/position, activity timers or arbitrary text."""
    p = obj(raw.get("provider"))
    player = obj(raw.get("player"))
    m = obj(raw.get("map"))
    r = obj(raw.get("round"))
    stamp = p.get("timestamp")
    if (p.get("appid") != 730 or p.get("steamid") != steamid or
            not integer(stamp, 1, 9_999_999_999)):
        return None, None
    # Spectator/dead-player view of someone else, coach, menus: fail closed.
    team = enum(player.get("team"), TEAM)
    if (player.get("steamid") != steamid or not team or
            player.get("activity") != "playing"):
        return stamp, None
    name = m.get("name")
    mode = enum(m.get("mode"), MODES)
    phase = enum(m.get("phase"), MAP_PHASES)
    rp = enum(r.get("phase"), ROUND_PHASES)
    rn = m.get("round")
    ct, t = obj(m.get("team_ct")).get("score"), obj(m.get("team_t")).get("score")
    if (not isinstance(name, str) or not MAP_RE.fullmatch(name) or not mode or
            not phase or not integer(rn, 0, 250) or not integer(ct, 0, 250) or
            not integer(t, 0, 250) or (phase == "live" and not rp)):
        return stamp, None
    stats = None
    if phase == "gameover" or (phase in {"live", "intermission"} and rp == "over"):
        values = obj(player.get("match_stats"))
        if all(integer(values.get(k)) for k in STAT_FIELDS):
            stats = {k: values[k] for k in STAT_FIELDS}
    return stamp, Frame(name, mode, phase, rp, rn, ct, t, team,
                        enum(r.get("win_team"), TEAM) if rp == "over" else None,
                        stats, stamp)


class Arena:
    def __init__(self, config, clock=monotonic):
        self.config = config
        self.clock = clock
        self.lock = RLock()
        self.slots = {p["id"]: p for p in config["players"]}
        self.primary, self.secondary = self.slots
        self.frames = {}
        self.last_stamp = {}
        self.received = {}
        self.completed = {}
        self.cards = {}
        self.mvp = None
        self.round_key = None
        self.previous_scene = None
        self.scene_id = 0

    def _fresh(self, slot, now):
        return (slot in self.frames and
                now - self.received.get(slot, -1e9) <= self.config["stale_seconds"])

    def _clear_round(self):
        self.completed.clear()
        self.cards.clear()
        self.mvp = None
        self.round_key = None

    def _reset_primary(self):
        self._clear_round()

    def ingest(self, slot, raw):
        stamp, frame = project(raw, self.slots[slot]["steamid"])
        if stamp is None:
            return False
        with self.lock:
            now = self.clock()
            fresh = self._fresh(slot, now)
            if slot in self.last_stamp and stamp < self.last_stamp[slot]:
                return False
            self.last_stamp[slot] = stamp
            self.received[slot] = now
            if not fresh or frame is None:
                self.completed.pop(slot, None)
                if slot == self.primary:
                    self._reset_primary()
            if frame is None:
                self.frames.pop(slot, None)
                return True
            old = self.frames.get(slot) if fresh else None
            if old and (old.identity != frame.identity or
                        frame.total < old.total or frame.round_number < old.round_number or
                        (frame.map_phase == "warmup" and old.map_phase != "warmup")):
                self.completed.pop(slot, None)
                if slot == self.primary:
                    self._reset_primary()
            self.frames[slot] = frame
            if frame.completed and frame.stats is not None:
                prev = self.completed.get(slot)
                # Consecutive completed rounds only; do not infer MVP on join.
                earned = bool(prev and prev[0].identity == frame.identity and
                              frame.total == prev[0].total + 1 and
                              frame.stats["mvps"] == prev[0].stats["mvps"] + 1)
                if prev and prev[0].key == frame.key:
                    earned = prev[1]
                self.completed[slot] = (frame, earned)
            self._capture_completed(now)
            return True

    def _capture_completed(self, now):
        if not self._fresh(self.primary, now):
            return
        primary = self.frames[self.primary]
        if not primary.completed:
            return
        # Do not treat a warmup packet as a completed round.
        if primary.map_phase not in {"live", "gameover", "intermission"}:
            return
        if self.round_key != primary.key:
            self.round_key = primary.key
            self.cards = {}
            self.mvp = None
        for slot in self.slots:
            if slot != self.primary and not self.config["shared_match"]:
                continue
            current = self.frames.get(slot)
            if (not self._fresh(slot, now) or not current or not current.completed
                    or current.key != primary.key):
                continue
            saved = self.completed.get(slot)
            if saved and saved[0].key == primary.key:
                self.cards[slot] = saved[0].stats.copy()
                if saved[1] and self.mvp is None:
                    self.mvp = slot

    def snapshot(self):
        with self.lock:
            now = self.clock()
            active = self._fresh(self.primary, now)
            frame = self.frames.get(self.primary) if active else None
            if not frame:
                self._reset_primary()
                scene = "idle"
            elif frame.map_phase == "warmup":
                scene = "warmup"
            elif frame.map_phase == "gameover":
                own_score = frame.ct if frame.team == "CT" else frame.t
                other_score = frame.t if frame.team == "CT" else frame.ct
                scene = "match_win" if own_score > other_score else (
                    "match_loss" if own_score < other_score else "match_draw")
            elif frame.map_phase == "intermission":
                scene = "intermission"
            elif frame.round_phase == "over":
                scene = "round_win" if frame.winner == frame.team else (
                    "round_loss" if frame.winner in TEAM else "round_over")
            elif frame.round_phase == "freezetime":
                scene = "freeze"
            else:
                scene = "live"
            completed = bool(frame and frame.completed and scene != "warmup")
            # Cards do not change during a live round, not even when secondary
            # connectivity or its observed player changes.
            card_values = self.cards if frame and scene != "warmup" else {}
            mvp = self.mvp if completed else None
            key = (scene, frame.identity if frame else None,
                   frame.total if frame else None,
                   frame.team if frame else None, mvp)
            if key != self.previous_scene:
                self.scene_id += 1
                self.previous_scene = key
            return {
                "version": "0.1.0", "mode": "competitive_conservative",
                "scene": scene, "scene_id": self.scene_id,
                "map": frame.map_name if frame else None,
                "game_mode": frame.mode if frame else None,
                "team": frame.team if frame else None,
                "score": {"CT": frame.ct, "T": frame.t} if frame else None,
                "round": frame.round_number if frame else None,
                "mvp": self.slots[mvp]["name"] if mvp else None,
                "players": [{"name": p["name"], "stats": card_values.get(slot)}
                            for slot, p in self.slots.items()],
            }
