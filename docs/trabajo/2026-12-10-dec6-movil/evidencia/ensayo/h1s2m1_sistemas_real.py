"""H1.S2.M1 · tablero de sistemas con Prometheus + Collector REALES. Sintético, base local descartable.
identidad emite métricas por OTLP al Collector real (pipeline recortado a métricas), Prometheus real las lee, y auditoría REAL responde."""
import json, os, pathlib, sys, time, urllib.request, urllib.error
ENS = pathlib.Path(__file__).resolve().parents[3] / '2026-12-01-ejec4-portal-ciclo/ensayo'
sys.path.insert(0, str(ENS))
from api import llamar, token

def http(url, cuerpo=None, metodo='GET'):
    r = urllib.request.Request(url, data=cuerpo, method=metodo, headers={'Content-Type': 'application/json'})
    try:
        with urllib.request.urlopen(r, timeout=15) as x: return x.status
    except urllib.error.HTTPError as e: return e.code

# tráfico conocido sobre identidad: 7 × 200 (jwks) y 3 × 4xx (login con credencial inválida)
est = [http('http://127.0.0.1:8081/.well-known/jwks.json') for _ in range(7)]
est += [http('http://127.0.0.1:8081/sesiones', json.dumps({'telefonoE164': '+59170000000', 'credencial': 'x' * 12, 'huellaDispositivo': 'a' * 32, 'plataforma': 'WEB'}).encode(), 'POST') for _ in range(3)]
print('tráfico emitido a identidad (estados):', sorted(est))
print('esperando exportación OTLP (paso 10 s) y scrape de Prometheus (5 s)…')
adm = token('USR000091')
def endpoints():
    s, r = llamar('auditoria', 'GET', '/indicadores/operacion/endpoints?limite=25', None, adm)
    if isinstance(r, dict) and 'endpoints' in r:
        return s, r.get('fuenteDisponible'), [(e['servicio'], e['metodo'], e['ruta'], e['solicitudes'], e['errores4xx'], e['errores5xx'], e.get('p95Ms')) for e in r['endpoints']]
    return s, None, r
for _ in range(24):
    time.sleep(5)
    s, fuente, lista = endpoints()
    if fuente and lista: break
print('GET /indicadores/operacion/endpoints →', s, 'fuenteDisponible=', fuente)
for e in lista: print('  ', e)

# --- comparación contra Prometheus directo (la pantalla = la fuente) ---
def prom(q):
    import urllib.parse
    d = json.load(urllib.request.urlopen('http://127.0.0.1:9090/api/v1/query?query=' + urllib.parse.quote(q), timeout=10))
    return [(r['metric'].get('service_name'), r['metric'].get('method'), r['metric'].get('uri'), float(r['value'][1])) for r in d['data']['result']]
print('\nPrometheus directo (increase 24h, sin actuator):')
for t in sorted(prom('sum by (service_name, method, uri) (increase(http_server_requests_milliseconds_count{uri!~"/actuator.*"}[24h]))')): print('  ', t)
print('p95 por ruta (ms) directo:', sorted(prom('histogram_quantile(0.95, sum by (service_name, method, uri, le) (increase(http_server_requests_milliseconds_bucket{uri!~"/actuator.*"}[24h])))'))[:3])
