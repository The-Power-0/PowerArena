import io
import tempfile
import unittest
from unittest.mock import patch
from pathlib import Path
import wave
import zipfile
import powerarena_soundpack as s

class PackTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.wav = self.root / "ct_win.wav"
        with wave.open(str(self.wav), "wb") as f:
            f.setparams((1, 2, 8000, 0, "NONE", "not compressed"))
            f.writeframes(b"\0\0" * 80)
    def tearDown(self):
        self.temp.cleanup()
    def test_detect_default_steam_installation(self):
        steam = self.root / "Steam"
        install = steam / "steamapps" / "common" / "Counter-Strike Global Offensive"
        (install / "game" / "csgo" / "cfg").mkdir(parents=True)
        self.assertEqual(s.detect_cs2([steam]), install)

    def test_detect_custom_library_and_install_directory(self):
        steam = self.root / "Steam"
        library = self.root / "Games and Apps"
        (steam / "steamapps").mkdir(parents=True)
        escaped = str(library).replace("\\", "\\\\")
        (steam / "steamapps" / "libraryfolders.vdf").write_text(
            '"libraryfolders" { "1" { "path" "' + escaped + '" } }', encoding="utf-8")
        install = library / "steamapps" / "common" / "CS2 Custom"
        (install / "game" / "csgo" / "cfg").mkdir(parents=True)
        (library / "steamapps" / "appmanifest_730.acf").write_text(
            '"AppState" { "installdir" "CS2 Custom" }', encoding="utf-8")
        self.assertEqual(s.detect_cs2([steam]), install)

    def test_detect_missing_or_invalid_manifest(self):
        steam = self.root / "Steam"
        (steam / "steamapps").mkdir(parents=True)
        (steam / "steamapps" / "appmanifest_730.acf").write_text(
            '"AppState" { "installdir" "../untrusted" }', encoding="utf-8")
        self.assertIsNone(s.detect_cs2([steam]))
        self.assertIsNone(s.detect_cs2([]))

    def test_pack(self):
        with zipfile.ZipFile(io.BytesIO(s.build_pack({"ct_win": self.wav}))) as z:
            self.assertEqual(z.namelist(), ["format.txt", "ct_win.wav"])
            self.assertEqual(z.read("format.txt"), s.FORMAT.encode())
            self.assertEqual(z.read("ct_win.wav"), self.wav.read_bytes())
    def test_mapping(self):
        (self.root / "unrelated.vpk").touch()
        self.assertEqual(s.match_folder(self.root), {"ct_win": self.wav})
        (self.root / "ct_win.mp3").touch()
        with self.assertRaises(ValueError): s.match_folder(self.root)
    def test_reject(self):
        for mapping in ({}, {"../bad": self.wav}, {"ct_win": self.root / "unrelated.vpk"}):
            with self.assertRaises((OSError, ValueError)): s.build_pack(mapping)
        bad = self.root / "bad.wav"; bad.write_bytes(b"not valid")
        with self.assertRaises(ValueError): s.build_pack({"ct_win": bad})
    def test_destination(self):
        url = "http://10.0.0.2:8787/setup/abcdefghijklmnop"
        self.assertEqual(s.destination(url + "/sound"), ("10.0.0.2", "/setup/abcdefghijklmnop/sound"))
        for bad in ("https://10.0.0.2:8787/setup/abcdefghijklmnop",
                    "http://8.8.8.8:8787/setup/abcdefghijklmnop", url+"?x=1",
                    "http://user@10.0.0.2:8787/setup/abcdefghijklmnop", url+"/pack"):
            with self.assertRaises(ValueError): s.destination(bad)
    def test_upload(self):
        inventory = __import__("json").dumps(dict.fromkeys(s.EVENTS, True)).encode()
        with patch.object(s, "request", side_effect=[inventory, b"OK", inventory]) as req:
            s.upload("local", b"test", ["ct_win"])
            self.assertEqual(req.call_count, 3)
        with patch.object(s, "request", side_effect=[b'{}']) as req:
            with self.assertRaises(ValueError): s.upload("local", b"test", ["ct_win"])
            self.assertEqual(req.call_count, 1)
    def test_s2v_adapter(self):
        source = self.root / "mvp_primary.vsnd_c"; source.write_bytes(b"mock")
        cli = self.root / "Source2Viewer-CLI"; cli.touch()
        def mock(args, **kw):
            self.assertEqual(args[1], "--input")
            self.assertEqual(Path(args[2]).name, "source.vsnd_c")
            (Path(args[4]) / "source.wav").write_bytes(self.wav.read_bytes())
            return __import__("types").SimpleNamespace(returncode=0)
        with patch.object(s.subprocess, "run", side_effect=mock):
            with zipfile.ZipFile(io.BytesIO(s.build_pack({"mvp_primary": source}, str(cli)))) as z:
                self.assertEqual(z.read("mvp_primary.wav"), self.wav.read_bytes())

if __name__ == "__main__":
    unittest.main()
