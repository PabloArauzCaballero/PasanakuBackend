# Upstream eco del banco de H3.S2.M8 (sintetico). Responde segun el id del camino /publico/grupos/<id>/bloques:
#   sano -> 200 · propio503 -> 503 con el contrato de la casa (lo manda el SERVICIO, Kong no lo toca)
#   colgado -> no responde en 60 s (504 del borde) · basura -> cabecera HTTP invalida (502 del borde)
#   corta -> cierra la conexion sin responder
import http.server, sys, time
class H(http.server.BaseHTTPRequestHandler):
    def do_GET(self):
        p = self.path
        print("LLEGO", p, flush=True)
        if p.startswith("/actuator/health"):
            return self._json(200, b'{"status":"UP"}')
        if "/colgado/" in p:
            time.sleep(60); return
        if "/corta/" in p:
            self.close_connection = True; self.connection.shutdown(2); return
        if "/basura/" in p:
            # linea de estado valida y una cabecera sin ':' -> nginx: "upstream sent invalid header" -> 502
            self.wfile.write(b"HTTP/1.1 200 OK\r\nCabecera sin dos puntos\r\n\r\n"); self.close_connection = True; return
        if "/propio503/" in p:
            return self._json(503, b'{"codigo":"AP-BD-06","mensaje":"La base tardo demasiado. Volve a intentar.","trazaId":"del-servicio"}')
        return self._json(200, b'{"eco":"llego"}')
    def _json(self, s, b):
        self.send_response(s); self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def log_message(self, *a): pass
http.server.ThreadingHTTPServer(("0.0.0.0", int(sys.argv[1])), H).serve_forever()
