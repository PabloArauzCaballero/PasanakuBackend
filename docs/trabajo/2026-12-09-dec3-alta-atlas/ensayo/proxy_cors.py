#!/usr/bin/env python3
"""Pasarela local de ensayo para la app Flutter WEB: /api/v1/<prefijo> -> servicio (de proxy.json) + CORS.
Sin esto el navegador bloquea la API por origen distinto. Solo ensayo local; no es el gateway real (Kong).
    python3 proxy_cors.py [puerto=8090]   (lee $ENSAYO_DIR/proxy.json)"""
import json, os, sys, urllib.request, urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

CONF = json.load(open(os.path.join(os.environ.get('ENSAYO_DIR', '/tmp/ensayo-ejec4'), 'proxy.json')))
PREFIJOS = sorted(CONF, key=len, reverse=True)

class H(BaseHTTPRequestHandler):
    def _cors(self):
        o = self.headers.get('Origin', '*')
        self.send_header('Access-Control-Allow-Origin', o)
        self.send_header('Access-Control-Allow-Headers', self.headers.get('Access-Control-Request-Headers', '*'))
        self.send_header('Access-Control-Allow-Methods', 'GET,POST,PUT,PATCH,DELETE,OPTIONS')
        self.send_header('Access-Control-Expose-Headers', '*')
    def _go(self):
        if self.command == 'OPTIONS':
            self.send_response(204); self._cors(); self.end_headers(); return
        ruta = self.path.split('?')[0]
        for p in PREFIJOS:
            if ruta == p or ruta.startswith(p + '/') or ruta.startswith(p + '?'):
                destino = CONF[p]['target'] + self.path[len('/api/v1'):]
                break
        else:
            self.send_response(404); self._cors(); self.end_headers(); return
        n = int(self.headers.get('Content-Length') or 0)
        cuerpo = self.rfile.read(n) if n else None
        req = urllib.request.Request(destino, data=cuerpo, method=self.command)
        for k, v in self.headers.items():
            if k.lower() not in ('host', 'origin', 'content-length', 'connection'):
                req.add_header(k, v)
        try:
            r = urllib.request.urlopen(req, timeout=30); st, hd, data = r.status, r.headers, r.read()
        except urllib.error.HTTPError as e:
            st, hd, data = e.code, e.headers, e.read()
        self.send_response(st)
        for k, v in hd.items():
            if k.lower() not in ('transfer-encoding', 'connection', 'access-control-allow-origin', 'content-length'):
                self.send_header(k, v)
        self._cors(); self.send_header('Content-Length', str(len(data))); self.end_headers(); self.wfile.write(data)
    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = do_OPTIONS = _go
    def log_message(self, f, *a):
        print(self.command, self.path.split('?')[0], flush=True)

ThreadingHTTPServer(('127.0.0.1', int(sys.argv[1]) if len(sys.argv) > 1 else 8090), H).serve_forever()
