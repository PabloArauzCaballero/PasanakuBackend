"""DOBLE DECLARADO (regla 65) del banco B7: upstream de eco y JWKS de identidad.

Devuelve 200 con el host que respondio, el camino y el X-Request-Id que le llegaron. En
/.well-known/jwks.json sirve el JWKS de una clave RSA SINTETICA de la sesion (no versionada).
No es ningun servicio real: el 404 de una baja que se ve aca es imposible (el eco no tiene rutas).
"""
import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

NOMBRE = os.environ.get("NOMBRE", "eco")
JWKS = os.environ.get("JWKS", "/banco/jwks.json")


class Eco(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def _responder(self):
        largo = int(self.headers.get("Content-Length") or 0)
        if largo:
            self.rfile.read(largo)
        if self.path == "/.well-known/jwks.json":
            with open(JWKS, "rb") as f:
                cuerpo = f.read()
        else:
            cuerpo = json.dumps({"eco": NOMBRE, "path": self.path,
                                 "x_request_id": self.headers.get("X-Request-Id")}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("X-Eco", NOMBRE)
        self.send_header("Content-Length", str(len(cuerpo)))
        self.end_headers()
        self.wfile.write(cuerpo)

    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = _responder

    def log_message(self, *args):
        pass


ThreadingHTTPServer(("0.0.0.0", 8080), Eco).serve_forever()
