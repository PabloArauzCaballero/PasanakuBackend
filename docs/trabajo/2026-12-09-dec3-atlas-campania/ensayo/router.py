#!/usr/bin/env python3
"""Router por prefijo (sustituye al gateway en el ensayo local). Lee $ENSAYO_DIR/proxy.json. Escucha en 127.0.0.1:8090."""
import json, os, urllib.request, urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

conf = json.load(open(os.path.join(os.environ.get("ENSAYO_DIR", "/tmp/ensayo"), "proxy.json")))
rutas = sorted(conf.items(), key=lambda kv: -len(kv[0]))


class H(BaseHTTPRequestHandler):
    def _go(self):
        destino = next((v["target"] for k, v in rutas if self.path.startswith(k)), None)
        if not destino:
            self.send_response(404); self.end_headers(); return
        n = int(self.headers.get("Content-Length") or 0)
        cuerpo = self.rfile.read(n) if n else None
        h = {k: v for k, v in self.headers.items() if k.lower() not in ("host", "content-length")}
        req = urllib.request.Request(destino + self.path[len("/api/v1"):], data=cuerpo, method=self.command, headers=h)
        try:
            r = urllib.request.urlopen(req, timeout=30); est, datos, cab = r.status, r.read(), r.headers
        except urllib.error.HTTPError as e:
            est, datos, cab = e.code, e.read(), e.headers
        self.send_response(est)
        for k, v in cab.items():
            if k.lower() not in ("transfer-encoding", "connection", "content-length"):
                self.send_header(k, v)
        self.send_header("Content-Length", str(len(datos))); self.end_headers(); self.wfile.write(datos)

    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = _go

    def log_message(self, *a):
        pass


ThreadingHTTPServer(("127.0.0.1", 8090), H).serve_forever()
