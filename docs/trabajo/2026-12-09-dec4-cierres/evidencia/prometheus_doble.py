"""DOBLE de Prometheus (regla 65): cumple el contrato que consume ConsultaPrometheus — GET /api/v1/query?query=…&time=… ->
{"status":"success","data":{"resultType":"vector","result":[{"metric":{…},"value":[ts,"n"]}]}}. NO es Prometheus ni el Collector;
solo destraba la corrida local. El modo sale del archivo $MODO. Datos sintéticos.  python3 prometheus_doble.py 9099 /tmp/modo"""
import json, sys, time, urllib.parse
from http.server import BaseHTTPRequestHandler, HTTPServer
PUERTO, MODO = int(sys.argv[1]), sys.argv[2]

def serie(svc, metodo, uri, v):
    return {"metric": {"service_name": svc, "method": metodo, "uri": uri}, "value": [1765238400, v]}

TOTAL = {
 'CORRECTO': [serie('grupos', 'GET', '/grupos/{id}', '120'), serie('aportes', 'POST', '/aportes/obligaciones/{obligacionId}/pago-con-saldo', '40'), serie('identidad', 'POST', '/sesiones', '75')],
 'EMPATE': [serie('grupos', 'GET', '/grupos', '50'), serie('aportes', 'GET', '/aportes', '50'), serie('aportes', 'GET', '/aportes/a', '50')],
 'VACIO': [],
 'NAN_Y_CERO': [serie('grupos', 'GET', '/grupos', 'NaN'), serie('aportes', 'GET', '/aportes', '0'), serie('identidad', 'GET', '/yo', '7')],
}
def cuerpo(q, modo):
    por = TOTAL.get(modo, TOTAL['CORRECTO'])
    if 'histogram_quantile' in q:
        return [serie(m['metric']['service_name'], m['metric']['method'], m['metric']['uri'], '84.5') for m in por[:2]]
    if '5..' in q:
        return [serie('identidad', 'POST', '/sesiones', '3')] if modo == 'CORRECTO' else []
    if '4..' in q:
        return [serie('grupos', 'GET', '/grupos/{id}', '9')] if modo == 'CORRECTO' else []
    return por

class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def do_GET(self):
        modo = open(MODO).read().strip()
        q = urllib.parse.parse_qs(urllib.parse.urlparse(self.path).query).get('query', [''])[0]
        if modo == 'ERROR_500':
            self.send_response(500); self.end_headers(); return
        if modo == 'LENTO':
            time.sleep(6)
        if modo == 'NO_JSON':
            self.send_response(200); self.end_headers(); self.wfile.write(b'<html>no es prometheus</html>'); return
        if modo == 'STATUS_ERROR':
            b = json.dumps({"status": "error", "errorType": "bad_data", "error": "parse error"}).encode()
        else:
            b = json.dumps({"status": "success", "data": {"resultType": "vector", "result": cuerpo(q, modo)}}).encode()
        self.send_response(200); self.send_header('Content-Type', 'application/json'); self.end_headers(); self.wfile.write(b)

HTTPServer(('127.0.0.1', PUERTO), H).serve_forever()
