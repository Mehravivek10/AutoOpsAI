#!/usr/bin/env python3
"""Loopback-only demo egress for one controlled weather feed and the built-in providers."""

import argparse
import json
import select
import socket
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

FIXTURE = "http://fixture.autoops.test/weather"
LIVE_HOSTS = {host + ":443": host for host in ("api.open-meteo.com", "earthquake.usgs.gov", "api.github.com", "api.worldbank.org")}


class DemoProxy(BaseHTTPRequestHandler):
    def do_HEAD(self):
        self.serve_fixture(include_body=False)

    def do_GET(self):
        self.serve_fixture(include_body=True)

    def serve_fixture(self, include_body):
        if self.path != FIXTURE:
            self.send_error(403)
            return
        phase_file = self.server.phase_file
        phase = phase_file.read_text().strip() if phase_file.exists() else "healthy"
        if phase not in {"healthy", "stale", "wrong-type", "out-of-range", "missing-field", "unavailable"}:
            self.send_error(500, "Invalid fixture phase")
            return
        if phase == "unavailable":
            self.send_error(503)
            return
        humidity = 140 if phase == "out-of-range" else 54
        current = {
            "time": int(time.time()) - (4 * 3600 if phase == "stale" else 0),
            "temperature_2m": "warm" if phase == "wrong-type" else 24.5,
            "relative_humidity_2m": humidity,
            "wind_speed_10m": 9.2,
        }
        if phase == "missing-field":
            del current["relative_humidity_2m"]
        body = json.dumps({
            "current": current,
            "current_units": {"temperature_2m": "°C", "relative_humidity_2m": "%", "wind_speed_10m": "km/h"},
        }).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        if include_body:
            self.wfile.write(body)

    def do_CONNECT(self):
        host = LIVE_HOSTS.get(self.path)
        if host is None:
            self.send_error(403)
            return
        try:
            upstream = socket.create_connection((host, 443), timeout=5)
        except OSError:
            self.send_error(502)
            return
        with upstream:
            try:
                self.send_response(200, "Connection Established")
                self.end_headers()
                self.connection.settimeout(10)
                upstream.settimeout(10)
                peers = {self.connection: upstream, upstream: self.connection}
                while True:
                    ready, _, _ = select.select(list(peers), [], [], 10)
                    if not ready:
                        return
                    for source in ready:
                        data = source.recv(16384)
                        if not data:
                            return
                        peers[source].sendall(data)
            except OSError:
                return


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--phase-file", type=Path, required=True)
    parser.add_argument("--port", type=int, default=8879)
    args = parser.parse_args()
    with ThreadingHTTPServer(("127.0.0.1", args.port), DemoProxy) as server:
        server.phase_file = args.phase_file
        print(f"Demo egress listening on 127.0.0.1:{args.port}", flush=True)
        server.serve_forever()


if __name__ == "__main__":
    main()
