"""Optional Chromium UI verification with Playwright (development dependency only)."""
from pathlib import Path
import copy
import json
import os
import sys
import threading
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))
sys.path.insert(0, str(ROOT / "tests"))
from playwright.sync_api import sync_playwright, expect
from powerarena.engine import Arena
from powerarena.server import Server, handler_for
from test_powerarena import CONFIG, packet

def main():
    config = copy.deepcopy(CONFIG)
    server = Server(("127.0.0.1", 0), handler_for(Arena(config)))
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    origin = f"http://127.0.0.1:{server.server_port}"

    def send(slot=0, **kwargs):
        url = origin + "/gsi/" + config["players"][slot]["id"]
        with urlopen(Request(url, data=json.dumps(packet(slot, **kwargs)).encode(),
                             headers={"Content-Type": "application/json"}), timeout=3) as r:
            assert r.status == 204

    try:
        with sync_playwright() as p:
            # Default: Playwright-installed Chromium. Override path if needed.
            args = {}
            if os.getenv("CHROMIUM_PATH"):
                args["executable_path"] = os.environ["CHROMIUM_PATH"]
            browser = p.chromium.launch(**args)
            for w,h in [(1920,1080),(1280,720)]:
                page = browser.new_page(viewport={"width":w,"height":h},device_scale_factor=1)
                errors = []
                page.on("pageerror", lambda error: errors.append(str(error)))
                page.on("console", lambda msg: errors.append(msg.text) if msg.type=="error" else None)
                page.goto(origin + "/?demo=1")
                logo = page.locator(".brand img")
                expect(logo).to_be_visible()
                assert logo.evaluate("(img) => img.complete && img.naturalWidth > 0")

                for scene, expected in [
                    ("warmup","WARMUP"), ("freeze","GET READY"), ("live","IN THE ARENA"),
                    ("round_win","ROUND WON"), ("round_loss","ROUND LOST"),
                    ("mvp","ROUND WON"), ("match_win","VICTORY"), ("idle","POWERARENA")
                ]:
                    page.locator(f'[data-demo="{scene}"]').click()
                    actual = page.locator("#headline").text_content()
                    assert actual == expected, (w, h, scene, expected, actual, errors)
                    print(f"{w}x{h}: {scene} PASS", flush=True)
                    if scene == "mvp":
                        assert page.locator("#mvp").is_visible()
                    if scene == "idle":
                        assert not page.locator("#scoreboard").is_visible()
                        assert "wordmark.svg" in page.locator("#headline").evaluate(
                            "(element) => getComputedStyle(element).backgroundImage")

                page.locator('[data-demo="live"]').click()
                expect(page.locator("#headline")).to_have_text("IN THE ARENA", timeout=5000)
                for selector in ["header",".center",".scoreboard",".player-row","footer"]:
                    box=page.locator(selector).bounding_box()
                    assert box and box["x"]>=-1 and box["y"]>=-1 and box["x"]+box["width"]<=w+1 and box["y"]+box["height"]<=h+1,(w,h,selector,box)
                assert not errors, errors
                print(f"{w}x{h}: eight demo scenes, viewport bounds and JS errors PASS")
                page.close()
            page=browser.new_page(viewport={"width":1280,"height":720})
            page.goto(origin)
            expect(page.locator("#connection-text")).to_have_text("CONNECTED", timeout=5000)
            send(0, phase="live", stamp=100)
            expect(page.locator("#headline")).to_have_text("IN THE ARENA", timeout=5000)
            assert not page.locator("#player-row").is_visible()
            send(0, phase="over", ct=5, winner="CT", stamp=101)
            expect(page.locator("#headline")).to_have_text("ROUND WON", timeout=5000)
            send(1, phase="over", ct=5, winner="CT", kills=15, stamp=101)
            expect(page.locator("#player-1 [data-stat=kills]")).to_have_text("15", timeout=5000)
            send(0, phase="live", ct=5, number=8, stamp=102, kills=20)
            expect(page.locator("#headline")).to_have_text("IN THE ARENA", timeout=5000)
            assert page.locator("#player-0 [data-stat=kills]").text_content() == "10"
            print("Live GSI-to-display transitions and frozen live-round stats PASS")
            browser.close()
    finally:
        server.shutdown()
        server.server_close()
        thread.join(timeout=2)

if __name__ == "__main__":
    main()
