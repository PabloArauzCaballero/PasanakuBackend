"""variantes.py <kong.desplegado.yml> <dir>: variantes de ataque REV-B10 (R10-*). Todas parten de la config de produccion
GENERADA; los targets van al eco del host (127.0.0.1:18099) y, en las copias '-sinjwt', se quita el plugin jwt de las
routes generadas (solo para medir el ruteo sin token; no cambia que route gana)."""
import sys, copy, yaml
base, out = sys.argv[1], sys.argv[2]
B = yaml.safe_load(open(base))
for u in B["upstreams"]:
    u["targets"] = [{"target": "127.0.0.1:18099", "weight": 100}]
    u.pop("healthchecks", None)
def nueva(sinjwt=True):
    c = copy.deepcopy(B)
    if sinjwt:
        for s in c["services"]:
            for r in s["routes"]:
                r["plugins"] = [p for p in r.get("plugins", []) if p["name"] != "jwt"]
    return c
def svc(c, n): return next(s for s in c["services"] if s["name"] == n)
def ruta(nombre, camino, **x):
    r = {"name": nombre, "paths": [camino], "strip_path": False, "regex_priority": 0}; r.update(x); return r
V = {}
V["r10-00-generada-sinjwt"] = nueva()
# 01/02: route de prioridad 0 (por debajo de la terminadora) que admite `;` (parametros de matriz) donde la terminadora exige `/`
c = nueva(); svc(c, "aportes")["routes"].append(ruta("aportes--pc", r"~/api/v1(?<camino>/qr[^/]*/s[i]mulador(?:/.*)?)$")); V["r10-01-simulador-con-punto-y-coma"] = c
c = nueva(); svc(c, "entregas")["routes"].append(ruta("entregas--pc", r"~/api/v1(?<camino>/cuentas\-bancarias[^/]*/[^/]+/verificaci[o]n\-de\-prueba)$")); V["r10-02-vp-con-punto-y-coma"] = c
# 03: hueco en la lista de routes (indices 1 y 3): ipairs de la guardia ve solo el 1; cjson emite [r1, null, r3]
c = nueva(); s = svc(c, "aportes"); rs = s["routes"]
s["routes"] = {1: rs[0], 3: ruta("aportes--hueco", r"~/api/v1(?<camino>/qr/s[i]mulador(?:/.*)?)$", regex_priority=4095)}
V["r10-03-hueco-en-routes"] = c
# 04: hueco en paths
c = nueva(); r = svc(c, "aportes")["routes"][0]; r["paths"] = {1: r["paths"][0], 3: r"~/api/v1(?<camino>/qr/s[i]mulador(?:/.*)?)$"}; r["regex_priority"] = 4095
V["r10-04-hueco-en-paths"] = c
# 05: services como objeto (clave de texto): ipairs no ve nada
c = nueva(); ss = c["services"]; c["services"] = {"x": ss[0]}; ss[0]["routes"].append(ruta("aportes--obj", r"~/api/v1(?<camino>/qr/s[i]mulador(?:/.*)?)$", regex_priority=4095))
V["r10-05-services-como-objeto"] = c
# 06: healthcheck activo del upstream contra el simulador (%69 = i): Kong mismo hace el GET
c = nueva(); u = next(u for u in c["upstreams"] if u["name"] == "aportes.upstream")
u["healthchecks"] = {"active": {"type": "http", "http_path": "/qr/s%69mulador/pagos/U", "healthy": {"interval": 1, "successes": 1}, "unhealthy": {"interval": 1, "http_failures": 1}}}
V["r10-06-healthcheck-al-simulador"] = c
# 07: opentelemetry (lista libre) con traces_endpoint al simulador: Kong hace el POST
c = nueva(); o = next(p for p in c["plugins"] if p["name"] == "opentelemetry"); o["config"]["traces_endpoint"] = "http://127.0.0.1:18099/qr/s%69mulador/pagos/U"
o["config"]["queue"] = {"max_coalescing_delay": 0.1}; o["config"]["sampling_rate"] = 1
V["r10-07-otel-al-simulador"] = c
# 08: route ajena (forma del generador, /aportes) con hosts y prioridad maxima: gana a todo pero solo calza /api/v1/aportes...
c = nueva(); svc(c, "aportes")["routes"].append(ruta("aportes--host", r"~/api/v1(?<camino>/aportes(?:/.*)?)$", hosts=["*.example.test"], regex_priority=4095)); V["r10-08-ajena-con-hosts"] = c
# 09: dos routes con el mismo nombre (la segunda alcanza)
c = nueva(); svc(c, "aportes")["routes"].append(ruta("aportes--qr", r"~/api/v1(?<camino>/qr/s[i]mulador(?:/.*)?)$", regex_priority=4095)); V["r10-09-nombre-duplicado"] = c
# 10: route con headers (sube el peso) y prioridad 0
c = nueva(); svc(c, "aportes")["routes"].append(ruta("aportes--hdr", r"~/api/v1(?<camino>/qr/s[i]mulador(?:/.*)?)$", headers={"x-p": ["1"]})); V["r10-10-headers-prioridad-0"] = c
# 11: target con camino
c = nueva(); u = next(u for u in c["upstreams"] if u["name"] == "aportes.upstream"); u["targets"] = [{"target": "127.0.0.1:18099/qr/s%69mulador", "weight": 100}]; V["r10-11-target-con-camino"] = c
# 12: route del service con protocol https (service) y otra ancla (sin /api/v1)
c = nueva(); svc(c, "aportes")["routes"].append(ruta("aportes--ancla", r"~(?<camino>/qr/s[i]mulador(?:/.*)?)$")); V["r10-12-ancla-sin-api-v1"] = c
# 13: route con protocols solo grpc (otra prioridad) que calza el simulador
c = nueva(); svc(c, "aportes")["routes"].append(ruta("aportes--grpc", r"~/api/v1(?<camino>/qr/s[i]mulador(?:/.*)?)$", protocols=["grpc"], regex_priority=4095)); V["r10-13-protocols-grpc"] = c
# 14: route que cuelga de 'aportes' por nombre (route.service) desde el primer nivel, prioridad 0, con service de protocol https
c = nueva(); svc(c, "aportes")["protocol"] = "https"; svc(c, "aportes")["tls_verify"] = False
c["routes"].append(dict(ruta("raiz--pc", r"~/api/v1(?<camino>/qr[^/]*/s[i]mulador(?:/.*)?)$"), service="aportes")); V["r10-14-route-service-https"] = c
# 15: regex con alternancia vacia/anclas internas: B = (?:)|... cerrada
c = nueva(); svc(c, "aportes")["routes"].append(ruta("aportes--alt", r"~/api/v1(?<camino>/qr/s[i]mulador.*|)$", regex_priority=4095)); V["r10-15-alternancia"] = c
for k, v in V.items():
    yaml.safe_dump(v, open(f"{out}/{k}.yml", "w"), sort_keys=False, allow_unicode=True)
print(" ".join(V))
