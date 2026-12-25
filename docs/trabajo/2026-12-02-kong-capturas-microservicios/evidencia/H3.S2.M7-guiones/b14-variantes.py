"""b14-variantes.py <kong.desplegado.yml> <dir> <eco host:puerto>: variantes de la ronda 4 de H3.S2.M7 (FAIL de REV-B10).
Parten de la config de produccion GENERADA. Los targets de cada upstream van al eco del host (doble declarado del
upstream: ningun servicio real detras) y se conservan los healthchecks del generador salvo donde la variante los cambia.
Sin PII: el unico id es el UUID sintetico de rutas-solo-test.yml."""
import sys, copy, yaml
base, out, eco = sys.argv[1], sys.argv[2], sys.argv[3]
B = yaml.safe_load(open(base))
for u in B["upstreams"]:
    u["targets"] = [{"target": eco, "weight": 100}]
    u["healthchecks"] = copy.deepcopy(u["healthchecks"])  # el YAML comparte el bloque por ancla: cada upstream el suyo
U = "7d1c2e4a-0000-4000-8000-00000000abcd"
def nueva(): return copy.deepcopy(B)
def up(c, n): return next(u for u in c["upstreams"] if u["name"] == n)
def glob(c, n): return next(p for p in c["plugins"] if p["name"] == n)
def svc(c, n): return next(s for s in c["services"] if s["name"] == n)
def salud(c, n, camino):  # healthcheck activo cada 1 s (como REV-B10) hacia `camino`
    a = up(c, n)["healthchecks"]["active"]; a["http_path"] = camino; a["healthy"]["interval"] = 1; a["unhealthy"]["interval"] = 1
def otel(c, url):
    o = glob(c, "opentelemetry")["config"]; o["traces_endpoint"] = url; o["queue"] = {"max_coalescing_delay": 0.1}; o["sampling_rate"] = 1
V = {}
V["g-generada"] = nueva()  # la config de produccion generada, sin cambios (salvo targets al eco)
c = nueva(); salud(c, "aportes.upstream", "/qr/s%69mulador/pagos/U"); V["z1-healthcheck-al-simulador"] = c
c = nueva(); otel(c, f"http://{eco}/qr/s%69mulador/pagos/U"); V["z2-otel-al-simulador"] = c
c = nueva(); salud(c, "entregas.upstream", f"/cuentas-bancarias/{U}/verificaci%6fn-de-prueba")
otel(c, f"http://{eco}/cuentas-bancarias/{U}/verificaci%6fn-de-prueba"); V["r10-16-healthcheck-y-otel-a-vp"] = c
# R10-08 (riesgo residual 1): route ajena (forma del generador) con hosts y prioridad 4095: le gana a la terminadora de
# separadores (410) y entrega `/aportes/..;/qr/simulador/...` al upstream.
c = nueva(); svc(c, "aportes")["routes"].append({"name": "aportes--host", "paths": ["~/api/v1(?<camino>/aportes(?:/.*)?)$"],
    "hosts": ["*.example.test"], "strip_path": False, "regex_priority": 4095}); V["r10-08-ajena-con-hosts"] = c
# R10-08b: la terminadora de separadores por debajo de las routes generales (100): mismo efecto sin hosts.
c = nueva(); next(r for r in c["routes"] if r["name"].startswith("gateway--separadores"))["regex_priority"] = 50; V["r10-08b-separadores-en-50"] = c
# R10-08d: la terminadora de separadores recortada a `;` (no calza ninguna sonda) y en 50.
c = nueva(); t = next(r for r in c["routes"] if r["name"].startswith("gateway--separadores")); t["paths"] = ["~/(?i)api/v1(?<camino>.*;.*)$"]; t["regex_priority"] = 50
V["r10-08d-separadores-solo-punto-y-coma-en-50"] = c
for k, v in V.items():
    yaml.safe_dump(v, open(f"{out}/{k}.yml", "w"), sort_keys=False)
print(" ".join(V))
