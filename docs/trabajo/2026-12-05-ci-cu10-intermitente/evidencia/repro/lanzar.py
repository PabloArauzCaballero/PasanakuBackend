# Lanza servidor.py desde el arbol indicado (sys.argv[1]); DEMORA_CIERRE_MS>0 demora el cierre del
# socket tras responder (fuerza el entrelazado de la carrera, fuera del repo).
import os, sys, time, http.server
sys.path.insert(0, sys.argv[1])
ms = int(os.environ.get("DEMORA_CIERRE_MS", "0"))
if ms:
    original = http.server.BaseHTTPRequestHandler.finish
    def finish(self):
        original(self); time.sleep(ms / 1000)
    http.server.BaseHTTPRequestHandler.finish = finish
from herramientas.proveedor_simulado import servidor
raise SystemExit(servidor.main(sys.argv[2:]))
