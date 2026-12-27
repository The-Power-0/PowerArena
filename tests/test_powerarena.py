import copy
import http.client
import json
import tempfile
import threading
import unittest
from pathlib import Path

from powerarena.config import create_config, load_config
from powerarena.engine import Arena, project
from powerarena.server import Server, handler_for, MAX_BODY

# Synthetic identities and tokens, never real user information.
CONFIG = {
    "stale_seconds": 15, "shared_match": True,
    "players": [
        {"id": "primary", "name": "Player One", "steamid": "76561190000000001", "token": "a"*32},
        {"id": "secondary", "name": "Player Two", "steamid": "76561190000000002", "token": "b"*32},
    ],
}


def packet(slot=0, *, phase="live", map_phase="live", team="CT", winner=None,
           ct=4, t=3, number=7, kills=10, mvps=1, stamp=100, map_name="de_mirage"):
    p = CONFIG["players"][slot]
    return {
        "provider": {"appid": 730, "steamid": p["steamid"], "timestamp": stamp},
        "auth": {"token": p["token"]},
        "map": {"name": map_name, "mode": "competitive", "phase": map_phase,
                "round": number, "team_ct": {"score": ct}, "team_t": {"score": t}},
        "round": {"phase": phase, "win_team": winner, "bomb": "planted"},
        "player": {"steamid": p["steamid"], "team": team, "activity": "playing",
                   "match_stats": {"kills": kills, "deaths": 5, "assists": 2,
                                   "mvps": mvps, "score": 25},
                   "state": {"health": 12, "flashed": 255},
                   "weapons": {"weapon_0": {"ammo_clip": 3}},
                   "position": "42,52,62"},
        "allplayers": {"x": {"position": "SECRET_POSITION"}},
        "bomb": {"countdown": 14.2, "position": "SECRET_BOMB"},
        "phase_countdowns": {"phase_ends_in": 2.7},
        "previously": {"player": {"state": {"health": 100}}},
    }


class EngineTests(unittest.TestCase):
    def setUp(self):
        self.now = 0
        self.config = copy.deepcopy(CONFIG)
        self.arena = Arena(self.config, lambda: self.now)

    def send(self, slot=0, **kwargs):
        return self.arena.ingest(self.config["players"][slot]["id"], packet(slot, **kwargs))

    def state(self):
        return self.arena.snapshot()

    def test_initial_idle(self):
        s = self.state()
        self.assertEqual(s["scene"], "idle")
        self.assertIsNone(s["score"])

    def test_secondary_cannot_drive_live_scene(self):
        self.send(1, phase="over", winner="CT")
        self.assertEqual(self.state()["scene"], "idle")

    def test_live_projection_no_tactical_or_stats(self):
        self.send()
        s = self.state()
        self.assertEqual(s["scene"], "live")
        self.assertEqual(s["score"], {"CT": 4, "T": 3})
        self.assertIsNone(s["players"][0]["stats"])
        serialized = json.dumps(s)
        for forbidden in ("health", "flashed", "ammo", "position", "SECRET", "countdown",
                          "steamid", "token", "allplayers", "previously"):
            self.assertNotIn(forbidden, serialized)
        stamp, frame = project(packet(), CONFIG["players"][0]["steamid"])
        self.assertIsNone(frame.stats)

    def test_round_transitions_and_dedup(self):
        self.send(phase="freezetime")
        self.assertEqual(self.state()["scene"], "freeze")
        self.send(phase="live")
        self.assertEqual(self.state()["scene"], "live")
        self.send(phase="over", winner="CT", ct=5)
        s = self.state()
        self.assertEqual(s["scene"], "round_win")
        self.send(phase="over", winner="CT", ct=5)
        self.assertEqual(self.state()["scene_id"], s["scene_id"])
        self.send(phase="over", winner="T", ct=5, t=4, number=8, stamp=101)
        self.assertEqual(self.state()["scene"], "round_loss")

    def test_matching_completed_stats_only_and_frozen_during_live(self):
        self.send(0, phase="over", winner="CT", ct=5)
        self.assertEqual(self.state()["players"][0]["stats"]["kills"], 10)
        self.assertIsNone(self.state()["players"][1]["stats"])
        self.send(1, phase="live", ct=5, kills=19)
        self.assertIsNone(self.state()["players"][1]["stats"])
        self.send(1, phase="over", winner="CT", ct=5, kills=12)
        self.assertEqual(self.state()["players"][1]["stats"]["kills"], 12)
        self.send(0, phase="live", ct=5, number=8, stamp=101, kills=27)
        self.send(1, phase="over", ct=5, number=7, stamp=101, kills=28)
        self.assertEqual(self.state()["players"][0]["stats"]["kills"], 10)
        self.assertEqual(self.state()["players"][1]["stats"]["kills"], 12)

    def test_mismatched_team_round_and_map(self):
        self.send(0, phase="over", winner="CT", ct=5)
        for kwargs in ({"team":"T"}, {"number":8}, {"map_name":"de_nuke"}, {"ct":6}):
            payload = {"phase":"over","ct":5, **kwargs}
            self.send(1, **payload)
            self.assertIsNone(self.state()["players"][1]["stats"])

    def test_shared_match_opt_in(self):
        self.config["shared_match"] = False
        self.send(0, phase="over", ct=5)
        self.send(1, phase="over", ct=5)
        self.assertIsNone(self.state()["players"][1]["stats"])

    def test_spectator_and_menu_fail_closed(self):
        self.send()
        for change in ({"steamid":"76561190000000009"}, {"activity":"menu"}, {"team":"SPECTATOR"}):
            p = packet(stamp=101)
            p["player"].update(change)
            self.assertTrue(self.arena.ingest("primary", p))
            self.assertEqual(self.state()["scene"], "idle")
            self.assertIsNone(self.state()["players"][0]["stats"])

    def test_bad_provider_rejected(self):
        p = packet()
        p["provider"]["steamid"] = CONFIG["players"][1]["steamid"]
        self.assertFalse(self.arena.ingest("primary", p))
        self.assertEqual(self.state()["scene"], "idle")

    def test_invalid_shape_fails_closed(self):
        p = packet()
        p["round"]["phase"] = ["live"]
        self.assertTrue(self.arena.ingest("primary", p))
        self.assertEqual(self.state()["scene"], "idle")

    def test_stale_primary_clears_scene_and_previous_stats(self):
        self.send(phase="over", ct=5)
        self.now = 16
        self.assertEqual(self.state()["scene"], "idle")
        self.assertIsNone(self.state()["players"][0]["stats"])
        self.send(phase="live", ct=5, stamp=105)
        self.assertEqual(self.state()["scene"], "live")
        self.assertIsNone(self.state()["players"][0]["stats"])

    def test_stale_secondary_not_captured(self):
        self.send(1, phase="over", ct=5)
        self.now = 16
        self.send(0, phase="over", ct=5)
        self.assertIsNone(self.state()["players"][1]["stats"])

    def test_out_of_order_rejected(self):
        self.send(stamp=105)
        self.assertFalse(self.send(stamp=100, phase="over", winner="T"))
        self.assertEqual(self.state()["scene"], "live")

    def test_mvp_only_consecutive_completed_boundary(self):
        self.send(0, phase="over", ct=5, mvps=9)
        self.assertIsNone(self.state()["mvp"])
        self.send(0, phase="live", ct=5, number=8, mvps=10, stamp=101)
        self.assertIsNone(self.state()["mvp"])
        self.send(0, phase="over", ct=6, number=8, mvps=10, stamp=102)
        self.assertEqual(self.state()["mvp"], "Player One")
        self.send(0, phase="over", ct=6, number=8, mvps=10, stamp=103)
        self.assertEqual(self.state()["mvp"], "Player One")
        self.send(0, phase="live", ct=6, number=9, stamp=104)
        self.assertIsNone(self.state()["mvp"])

    def test_warmup_does_not_capture_stats(self):
        self.send(phase="over", map_phase="warmup", mvps=5)
        self.assertEqual(self.state()["scene"], "warmup")
        self.assertIsNone(self.state()["players"][0]["stats"])

    def test_map_change_or_score_reset_clears_stats(self):
        for change in ({"map_name":"de_nuke"},{"ct":0,"t":0,"number":0}):
            self.send(phase="over", ct=5, winner="CT", stamp=100)
            self.send(phase="live", stamp=101, **change)
            self.assertIsNone(self.state()["players"][0]["stats"])
            self.arena = Arena(self.config, lambda: self.now)

    def test_halftime_and_match_result(self):
        self.send(map_phase="intermission", phase="over", ct=8, t=4)
        self.assertEqual(self.state()["scene"], "intermission")
        self.send(team="T", phase="freezetime", ct=4, t=8, number=12, stamp=101)
        self.assertEqual(self.state()["team"], "T")
        self.send(team="T", map_phase="gameover", phase="over", ct=9, t=13, number=22, stamp=102)
        self.assertEqual(self.state()["scene"], "match_win")
        self.send(team="CT", map_phase="gameover", phase="over", ct=9, t=13, number=22, stamp=103)
        self.assertEqual(self.state()["scene"], "match_loss")
        self.send(team="CT", map_phase="gameover", phase="over", ct=12, t=12, number=24, stamp=104)
        self.assertEqual(self.state()["scene"], "match_draw")


class SetupTests(unittest.TestCase):
    def test_setup_non_overwriting_and_minimal_subscriptions(self):
        with tempfile.TemporaryDirectory() as d:
            ids = [p["steamid"] for p in CONFIG["players"]]
            paths = create_config(d, "http://192.168.1.10:8787", ["One","Two"], ids)
            cfg = load_config(paths[0])
            self.assertFalse(cfg["shared_match"])
            self.assertNotEqual(cfg["players"][0]["token"], cfg["players"][1]["token"])
            for i,path in enumerate(paths[1:]):
                content = path.read_text()
                self.assertIn(cfg["players"][i]["token"], content)
                for key in ("player_state", "player_weapons", "allplayers", "bomb", "phase_countdowns", "position"):
                    self.assertNotIn(key, content)
            with self.assertRaises(FileExistsError):
                create_config(d, "http://192.168.1.10:8787", ["One","Two"], ids)
            self.assertEqual(load_config(paths[0]), cfg)

    def test_invalid_url_and_duplicate_ids(self):
        with tempfile.TemporaryDirectory() as d:
            ids = [p["steamid"] for p in CONFIG["players"]]
            for url in ("localhost", "http://host:80/path", "http://host:80/\n", "http://host", "http://user:pass@host:80"):
                with self.assertRaises(ValueError):
                    create_config(d, url, ["One","Two"], ids)
            with self.assertRaises(ValueError):
                create_config(d, "http://host:80", ["One","Two"], [ids[0],ids[0]])


class HTTPTests(unittest.TestCase):
    def setUp(self):
        self.server = Server(("127.0.0.1",0),handler_for(Arena(copy.deepcopy(CONFIG))))
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        self.conn = http.client.HTTPConnection("127.0.0.1",self.server.server_port, timeout=3)

    def tearDown(self):
        self.conn.close()
        self.server.shutdown()
        self.server.server_close()
        self.thread.join(timeout=2)

    def request(self, method, path, raw=None, headers=None):
        self.conn.request(method,path,raw,headers or {})
        response=self.conn.getresponse()
        body=response.read()
        return response.status,body,response.getheaders()

    def test_http_end_to_end(self):
        status, body, headers=self.request("GET","/")
        self.assertEqual(status,200)
        self.assertIn(b"PowerArena",body)
        self.assertIn(("Cache-Control","no-store"),headers)
        self.assertEqual(self.request("POST","/gsi/primary",json.dumps(packet()))[0],204)
        status,body,_=self.request("GET","/api/v1/state")
        self.assertEqual(status,200)
        self.assertEqual(json.loads(body)["scene"],"live")
        for text in (b"SECRET",b"token",b"steamid",b"health"):
            self.assertNotIn(text,body)

    def test_official_branding_assets(self):
        from pathlib import Path
        base = Path(__file__).resolve().parents[1] / "assets" / "branding"
        for url, name in (("/favicon.svg", "PowerArena-Monogram.svg"),
                          ("/wordmark.svg", "PowerArena-Wordmark.svg")):
            status, body, headers = self.request("GET", url)
            self.assertEqual(status, 200)
            self.assertIn(("Content-Type", "image/svg+xml"), headers)
            self.assertEqual(body, (base / name).read_bytes())
        self.assertIn(b'src="/wordmark.svg"', self.request("GET", "/")[1])

    def test_unauthorized_bad_source_malformed_body(self):
        p=packet()
        p["auth"]["token"]="wrong"
        self.assertEqual(self.request("POST","/gsi/primary",json.dumps(p))[0],403)
        self.assertEqual(self.request("POST","/gsi/primary",json.dumps(packet(1)))[0],403)
        self.assertEqual(self.request("POST","/gsi/primary","{")[0],400)
        self.assertEqual(self.request("POST","/gsi/primary","[]")[0],400)
        self.assertEqual(self.request("POST","/gsi/primary","x"*(MAX_BODY+1))[0],413)
        self.assertEqual(self.request("GET","/api/v1/raw")[0],404)
        self.assertEqual(self.request("GET","/config/arena.json")[0],404)
        self.assertEqual(self.request("POST","/api/v1/state","{}")[0],404)
        self.assertEqual(json.loads(self.request("GET","/api/v1/state")[1])["scene"],"idle")


if __name__ == "__main__":
    unittest.main()
