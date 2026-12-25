# DOBLE declarado (regla 65) del revisor REV-B6: eco de upstream (devuelve el request-target crudo que recibe,
# su X-Request-Id y el nombre del doble en la cabecera X-Eco) + JWKS sintetico de identidad.
import json, os, http.server, socketserver
NOMBRE = os.environ.get("NOMBRE", "eco"); JWKS = os.environ.get("JWKS")
class H(http.server.BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    def _r(self):
        n = int(self.headers.get("Content-Length") or 0)
        if n: self.rfile.read(n)
        if self.path.endswith("/.well-known/jwks.json") and JWKS:
            b = open(JWKS, "rb").read()
        else:
            b = json.dumps({"ECO": NOMBRE, "path": self.path, "rid": self.headers.get_all("X-Request-Id")}).encode()
        self.send_response(200); self.send_header("Content-Type", "application/json"); self.send_header("X-Eco", NOMBRE)
        self.send_header("Content-Length", str(len(b))); self.end_headers()
        if self.command != "HEAD": self.wfile.write(b)
    do_GET = do_POST = do_PUT = do_PATCH = do_DELETE = do_HEAD = do_OPTIONS = _r
    def log_message(self, *a): pass
class S(socketserver.ThreadingMixIn, http.server.HTTPServer): daemon_threads = True
S(("0.0.0.0", 8080), H).serve_forever()
