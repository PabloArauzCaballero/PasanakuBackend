#!/usr/bin/env python3
"""Sustituto local de Kong para el ensayo: /api/v1/<ruta> -> servicio, segun la ruta completa de cada OpenAPI.

No es el gateway real (declarado en el reporte): solo enruta por prefijo, reenvia cabeceras y cuerpo tal cual.
Uso: python3 proxy_local.py [puerto=8080]
"""
import json, os, sys, urllib.request, urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import pathlib, re
RAIZ = pathlib.Path(__file__).resolve().parents[4]
PUERTOS = {"identidad": 8081, "entregas": 8082, "aportes": 8083, "cumplimiento": 8084, "organizador": 8085, "grupos": 8086,
           "nucleo-financiero": 8087, "auditoria": 8088, "garantia": 8089, "transparencia": 8090, "notificaciones": 8091,
           "tarifas": 8092, "publicidad": 8093, "kyc": 8094, "conversaciones": 8095, "erp": 8096, "inversiones": 8097}
# Ruta completa -> servicio, leida de cada OpenAPI (identidad y kyc comparten el prefijo /usuarios: solo la ruta completa decide).
RUTAS = []
for svc, puerto in PUERTOS.items():
    y = RAIZ / f"servicios/{svc}/src/main/resources/openapi/{svc}.yaml"
    if y.exists():
        for m in re.finditer(r"^  (/[^\s:]*):\s*$", y.read_text(), re.M):
            rx = re.compile("^" + re.sub(r"\{[^}]+\}", "[^/?]+", m.group(1)) + r"(\?.*)?$")
            RUTAS.append((len(m.group(1)), rx, puerto))
RUTAS.sort(key=lambda t: -t[0])


class H(BaseHTTPRequestHandler):
    def _pasar(self):
        ruta = self.path[len("/api/v1"):]
        for _, rx, puerto in RUTAS:
            if rx.match(ruta):
                destino = f"http://127.0.0.1:{puerto}{ruta}"
                break
        else:
            self.send_response(404); self.end_headers(); return
        n = int(self.headers.get("Content-Length") or 0)
        cuerpo = self.rfile.read(n) if n else None
        cab = {k: v for k, v in self.headers.items() if k.lower() not in ("host", "connection")}
        req = urllib.request.Request(destino, data=cuerpo, method=self.command, headers=cab)
        try:
            r = urllib.request.urlopen(req, timeout=60); est, cabs, datos = r.status, r.headers, r.read()
        except urllib.error.HTTPError as e:
            est, cabs, datos = e.code, e.headers, e.read()
        self.send_response(est)
        for k, v in cabs.items():
            if k.lower() not in ("transfer-encoding", "connection", "content-length"):
                self.send_header(k, v)
        self.send_header("Content-Length", str(len(datos))); self.end_headers(); self.wfile.write(datos)

    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = _pasar

    def log_message(self, *a):
        pass


ThreadingHTTPServer(("127.0.0.1", int(sys.argv[1]) if len(sys.argv) > 1 else 8080), H).serve_forever()
