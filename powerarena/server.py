"""Minimal HTTP LAN receiver, fixed route allowlist, no external dependencies."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit
from hmac import compare_digest
import json

from .engine import Arena, obj

MAX_BODY = 256 * 1024
WEB_DIR = Path(__file__).with_name("web")
STATIC = {
    "/": ("index.html", "text/html; charset=utf-8"),
    "/app.js": ("app.js", "text/javascript; charset=utf-8"),
    "/styles.css": ("styles.css", "text/css; charset=utf-8"),
    "/favicon.svg": ("favicon.svg", "image/svg+xml"),
    "/wordmark.svg": ("wordmark.svg", "image/svg+xml"),
}


def handler_for(arena):
    assets = {route: ((WEB_DIR / file).read_bytes(), mime)
              for route, (file, mime) in STATIC.items()}

    class Handler(BaseHTTPRequestHandler):
        server_version = "PowerArena/0.1.0"

        def setup(self):
            super().setup()
            self.connection.settimeout(5)

        def log_message(self, *args):
            # No payloads, paths, identifiers, auth or peer access logs.
            pass

        def _reply(self, status, body=b"", content_type="application/json"):
            self.send_response(status)
            self.send_header("Content-Type", content_type)
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            self.send_header("Referrer-Policy", "no-referrer")
            self.send_header("Content-Security-Policy",
                             "default-src 'self'; script-src 'self'; style-src 'self'; "
                             "img-src 'self'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'")
            self.end_headers()
            try:
                self.wfile.write(body)
            except (BrokenPipeError, ConnectionResetError):
                pass

        def _json(self, status, payload):
            self._reply(status, json.dumps(payload, separators=(",", ":")).encode())

        def do_GET(self):
            path = urlsplit(self.path).path
            if path in assets:
                body, mime = assets[path]
                self._reply(200, body, mime)
            elif path == "/api/v1/state":
                self._json(200, arena.snapshot())
            elif path == "/health":
                self._json(200, {"status": "ok", "version": "0.1.0"})
            else:
                self._json(404, {"error": "not found"})

        def do_POST(self):
            path = urlsplit(self.path).path
            slot = path.removeprefix("/gsi/")
            if path != f"/gsi/{slot}" or slot not in arena.slots:
                self._json(404, {"error": "not found"})
                return
            if self.headers.get("Transfer-Encoding"):
                self._json(400, {"error": "unsupported transfer encoding"})
                return
            try:
                length = int(self.headers.get("Content-Length", "0"))
            except ValueError:
                length = 0
            if not 0 < length <= MAX_BODY:
                self._json(413 if length > MAX_BODY else 400, {"error": "invalid length"})
                return
            try:
                raw = json.loads(self.rfile.read(length))
            except (UnicodeError, ValueError, RecursionError, TimeoutError):
                self._json(400, {"error": "invalid JSON"})
                return
            if not isinstance(raw, dict):
                self._json(400, {"error": "invalid JSON object"})
                return
            token = obj(raw.get("auth")).get("token")
            if not isinstance(token, str) or not compare_digest(
                    token.encode("utf-8", errors="replace"), arena.slots[slot]["token"].encode()):
                self._json(403, {"error": "unauthorized"})
                return
            if not arena.ingest(slot, raw):
                self._json(400, {"error": "invalid source or old packet"})
                return
            self._reply(204)

    return Handler


class Server(ThreadingHTTPServer):
    daemon_threads = True


def serve(config, host, port):
    arena = Arena(config)
    with Server((host, port), handler_for(arena)) as server:
        print(f"PowerArena listening on {host}:{port} (LAN only)", flush=True)
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
