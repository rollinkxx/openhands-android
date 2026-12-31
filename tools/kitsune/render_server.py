#!/usr/bin/env python3
"""Tiny local server for tools/kitsune/render.html.

Serves build/kitsune/kitsune.bundle.js (from tools/kitsune/build.mjs), the
renderer page, and saves the PNG frames that the page posts back into
build/kitsune/frames. Then run tools/kitsune/pack_frames.py to build the
app asset.

    python3 tools/kitsune/render_server.py [port]     (default 3004)
"""

import base64
import os
import stat
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parents[2]
TOOLS = ROOT / "tools/kitsune"
BUNDLE = ROOT / "build/kitsune/kitsune.bundle.js"
OUT = ROOT / "build/kitsune/frames"
PORT = int(sys.argv[1]) if len(sys.argv) > 1 else 3004


class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):
        pass

    def send_bytes(self, code, body, content_type):
        self.send_response(code)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def do_GET(self):
        path = urlparse(self.path).path
        if path in ("/", "/render.html"):
            self.send_bytes(200, (TOOLS / "render.html").read_bytes(), "text/html; charset=utf-8")
            return
        if path == "/kitsune.bundle.js":
            if not BUNDLE.exists():
                self.send_bytes(404, b"run node tools/kitsune/build.mjs first", "text/plain")
                return
            self.send_bytes(200, BUNDLE.read_bytes(), "text/javascript; charset=utf-8")
            return
        if path == "/__status":
            status = OUT / "status.txt"
            self.send_bytes(200, status.read_bytes() if status.exists() else b"running", "text/plain; charset=utf-8")
            return
        self.send_bytes(404, b"not found", "text/plain")

    def do_POST(self):
        path = urlparse(self.path).path
        length = int(self.headers.get("Content-Length") or 0)
        body = self.rfile.read(length)
        OUT.mkdir(parents=True, exist_ok=True)
        if path.startswith("/__frame/"):
            name = os.path.basename(path)
            if not name.endswith(".png"):
                self.send_bytes(400, b"bad name", "text/plain")
                return
            (OUT / name).write_bytes(base64.b64decode(body))
            self.send_bytes(200, b"ok", "text/plain")
            return
        if path == "/__done":
            (OUT / "status.txt").write_bytes(body)
            self.send_bytes(200, b"ok", "text/plain")
            return
        if path == "/__error":
            (OUT / "status.txt").write_bytes(b"ERROR: " + body)
            self.send_bytes(200, b"ok", "text/plain")
            return
        self.send_bytes(404, b"not found", "text/plain")


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    status = OUT / "status.txt"
    if status.exists():
        status.unlink()
    print(f"serving {ROOT} on 0.0.0.0:{PORT}", flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
