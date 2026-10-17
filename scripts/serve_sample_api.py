#!/usr/bin/env python3
"""Serve the sample trivia server in api/sample on this machine.

A static file server that behaves like a good static host: the right Content-Type for
every file, a strong ETag (the SHA-256 of the file) with 304 Not Modified for a matching
If-None-Match, single byte ranges, no directory listings, and one log line per request.

Usage:
  python3 scripts/serve_sample_api.py                       serves http://127.0.0.1:8787
  python3 scripts/serve_sample_api.py --port 9000           another port
  python3 scripts/serve_sample_api.py --host 0.0.0.0        every network interface
  python3 scripts/serve_sample_api.py --root DIR            another tree with a v1/ folder

To use it from a debug build of the app on a device or an emulator, forward the port and
set the server address to http://127.0.0.1:8787 in Settings:
  adb reverse tcp:8787 tcp:8787
Release builds only read https servers.

Needs Python 3.10 or newer, standard library only. Stop it with Ctrl+C.
"""

import argparse
import hashlib
import re
import sys
import urllib.parse
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
DEFAULT_ROOT = REPO_ROOT / "api" / "sample"
CONTENT_TYPES = {
    ".json": "application/json; charset=utf-8",
    ".png": "image/png",
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".webp": "image/webp",
    ".ttf": "font/ttf",
    ".otf": "font/otf",
    ".ogg": "audio/ogg",
    ".opus": "audio/ogg",
    ".mp3": "audio/mpeg",
    ".m4a": "audio/mp4",
    ".txt": "text/plain; charset=utf-8",
}
SINGLE_RANGE = re.compile(r"bytes=(\d*)-(\d*)")


class SampleHandler(BaseHTTPRequestHandler):
    server_version = "TriviaSample/1"
    # Every response states its length, so connections can stay open between requests.
    protocol_version = "HTTP/1.1"
    root = DEFAULT_ROOT

    def do_GET(self):
        self.respond(with_body=True)

    def do_HEAD(self):
        self.respond(with_body=False)

    def file_for_request(self):
        """The file a request names, or None: no directories, hidden files or escapes from root."""
        path = urllib.parse.unquote(urllib.parse.urlsplit(self.path).path)
        parts = [part for part in path.split("/") if part]
        if not parts or any(part in (".", "..") or part.startswith(".") or "\\" in part or "\0" in part for part in parts):
            return None
        candidate = self.root.joinpath(*parts)
        try:
            resolved = candidate.resolve(strict=True)
        except (OSError, RuntimeError):
            return None
        return resolved if resolved.is_file() and resolved.is_relative_to(self.root.resolve()) else None

    def respond(self, with_body):
        path = self.file_for_request()
        if path is None:
            self.send_plain(HTTPStatus.NOT_FOUND, with_body)
            return
        data = path.read_bytes()
        etag = '"' + hashlib.sha256(data).hexdigest() + '"'
        tags = [tag.strip() for tag in (self.headers.get("If-None-Match") or "").split(",")]
        if etag in tags or "*" in tags:
            self.send_response(HTTPStatus.NOT_MODIFIED)
            self.send_header("ETag", etag)
            self.end_headers()
            return
        status, body, content_range = HTTPStatus.OK, data, None
        requested = SINGLE_RANGE.fullmatch((self.headers.get("Range") or "").strip())
        if requested and requested.group(1) + requested.group(2):
            first, last = requested.groups()
            start = int(first) if first else max(0, len(data) - int(last))
            end = min(int(last), len(data) - 1) if first and last else len(data) - 1
            if start >= len(data) or start > end:
                self.send_response(HTTPStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                self.send_header("Content-Range", f"bytes */{len(data)}")
                self.send_header("Content-Length", "0")
                self.end_headers()
                return
            status, body, content_range = HTTPStatus.PARTIAL_CONTENT, data[start : end + 1], f"bytes {start}-{end}/{len(data)}"
        self.send_response(status)
        self.send_header("Content-Type", CONTENT_TYPES.get(path.suffix.lower(), "application/octet-stream"))
        self.send_header("Content-Length", str(len(body)))
        self.send_header("ETag", etag)
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Cache-Control", "no-cache")
        if content_range:
            self.send_header("Content-Range", content_range)
        self.end_headers()
        if with_body:
            self.wfile.write(body)

    def send_plain(self, status, with_body):
        body = f"{status.value} {status.phrase}\n".encode()
        self.send_response(status)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if with_body:
            self.wfile.write(body)

    def log_message(self, format, *args):  # noqa: A002 - the name BaseHTTPRequestHandler uses
        sys.stderr.write(f"{self.address_string()} {format % args}\n")


def main():
    parser = argparse.ArgumentParser(description="Serve the sample trivia server (api/sample).")
    parser.add_argument("--host", default="127.0.0.1", help="the address to listen on (default 127.0.0.1)")
    parser.add_argument("--port", type=int, default=8787, help="the port to listen on (default 8787)")
    parser.add_argument("--root", type=Path, default=DEFAULT_ROOT, help="the folder that holds v1/ (default api/sample)")
    args = parser.parse_args()
    if not (args.root / "v1" / "catalog.json").is_file():
        parser.error(f"{args.root} has no v1/catalog.json")
    SampleHandler.root = args.root.resolve()
    server = ThreadingHTTPServer((args.host, args.port), SampleHandler)
    shown_host = f"[{args.host}]" if ":" in args.host else args.host
    print(f"Serving {SampleHandler.root} at http://{shown_host}:{args.port}/v1/catalog.json (Ctrl+C stops)", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
