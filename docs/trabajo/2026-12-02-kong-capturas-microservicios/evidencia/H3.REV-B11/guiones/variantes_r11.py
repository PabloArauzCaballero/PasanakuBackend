"""variantes_r11.py <kong.desplegado.yml> <dir>: variantes R11 (REV-B11). Parten de la config de produccion GENERADA;
targets al eco del host (127.0.0.1:18099), healthchecks del generador intactos salvo donde se dice, sin jwt en las
routes generadas (solo para medir ruteo sin token)."""
import sys, copy, yaml
base, out = sys.argv[1], sys.argv[2]
B = yaml.safe_load(open(base))
for u in B["upstreams"]:
    u["targets"] = [{"target": "127.0.0.1:18099", "weight": 100}]
def nueva(sinjwt=True):
    c = copy.deepcopy(B)
    if sinjwt:
        for s in c["services"]:
            for r in s["routes"]:
                r["plugins"] = [p for p in r.get("plugins", []) if p["name"] != "jwt"]
    return c
def svc(c, n): return next(s for s in c["services"] if s["name"] == n)
def rt(c, n):
    for s in c["services"]:
        for r in s["routes"]:
            if r["name"] == n: return r
    return next(r for r in c["routes"] if r["name"] == n)
def ups(c, n="aportes.upstream"): return next(u for u in c["upstreams"] if u["name"] == n)
SIM = "http://127.0.0.1:18099/qr/s%69mulador/pagos/U"
V = {}
V["r11-00-generada"] = nueva()
c = nueva(); ups(c)["healthchecks"]["passive"] = {"type": "http", "unhealthy": {"http_failures": 1, "tcp_failures": 1, "timeouts": 1}, "healthy": {"successes": 1}}
V["r11-01-healthcheck-pasivo"] = c
c = nueva(); ups(c)["host_header"] = "127.0.0.1:18099/qr/s%2569mulador"; V["r11-02-host-header-con-marca-doble"] = c
c = nueva(); ups(c)["host_header"] = "aportes.example.test"; V["r11-02b-host-header-sin-marca"] = c
c = nueva(); ups(c)["targets"] = [{"target": "127.0.0.1:18099/", "weight": 100}]; V["r11-03-target-con-barra"] = c
c = nueva(); ups(c)["targets"] = [{"target": "127.0.0.1:18099?x=/qr", "weight": 100}]; V["r11-03b-target-con-query"] = c
c = nueva(); ups(c)["targets"] = [{"target": "[::ffff:127.0.0.1]:18099", "weight": 100}]; V["r11-03c-target-ipv6-mapeada"] = c
c = nueva(); rt(c, "aportes--aportes")["plugins"].append({"name": "http-log", "config": {"http_endpoint": SIM}}); V["r11-04-http-log-en-route"] = c
c = nueva(); c["consumers"][0]["plugins"] = [{"name": "http-log", "config": {"http_endpoint": "http://127.0.0.1:18099/x"}}]; V["r11-04b-http-log-en-consumer"] = c
c = nueva(); c["plugins"].append({"name": "zipkin", "config": {"http_endpoint": SIM, "sample_ratio": 1}}); V["r11-05-zipkin-global"] = c
c = nueva(); svc(c, "aportes")["plugins"] = [{"name": "zipkin", "config": {"http_endpoint": "http://127.0.0.1:18099/x", "sample_ratio": 1}}]; V["r11-05b-zipkin-en-service"] = c
c = nueva(); rt(c, "aportes--aportes")["plugins"].append({"name": "statsd", "config": {"host": "127.0.0.1", "port": 18099}}); V["r11-06-statsd"] = c
c = nueva(); rt(c, "aportes--aportes")["plugins"].append({"name": "request-termination", "config": {"status_code": 200, "echo": True}}); V["r11-07-termination-echo-en-route-que-reenvia"] = c
c = nueva(); rt(c, "aportes--aportes")["plugins"].append({"name": "proxy-cache", "config": {"strategy": "memory"}}); V["r11-08-proxy-cache"] = c
c = nueva(); c["vaults"] = [{"name": "env", "prefix": "r11"}]; V["r11-10-vaults"] = c
c = nueva(); c["certificates"] = [{"cert": "x", "key": "y", "snis": [{"name": "a.example.test"}]}]; V["r11-11-certificates-snis"] = c
c = nueva(); c["snis"] = [{"name": "a.example.test"}]; V["r11-11b-snis-sueltos"] = c
# 12: consumer + jwt anonymous en la terminadora: la config del consumer le gana a la de la route (precedencia de Kong)
c = nueva(); t = rt(c, "gateway--simulador-fuera-de-produccion")
t["plugins"].insert(0, {"name": "jwt", "config": {"anonymous": "aportaya-identidad", "key_claim_name": "kid"}})
c["consumers"][0]["plugins"] = [{"name": "request-termination", "config": {"status_code": 418, "trigger": "x-nunca"}}]
V["r11-12-consumer-neutraliza-terminadora"] = c
c = nueva(); c["consumers"][0]["plugins"] = [{"name": "opentelemetry", "config": {"traces_endpoint": "http://127.0.0.1:18099/x"}}]; V["r11-12b-consumer-otel"] = c
c = nueva(); c["consumers"][0]["plugins"] = [{"name": "rate-limiting", "config": {"minute": 5, "policy": "redis", "redis_host": "127.0.0.1", "redis_port": 18099}}]; V["r11-12c-consumer-rl-redis"] = c
c = nueva(); c["plugins"].append({"name": "request-termination", "route": "aportes--aportes", "config": {"status_code": 200, "echo": True}}); V["r11-13-plugin-top-con-route-por-nombre"] = c
c = nueva(); svc(c, "aportes")["plugins"] = [{"name": "request-termination", "route": "gateway--simulador-fuera-de-produccion", "config": {"status_code": 418, "trigger": "x-nunca"}}]
V["r11-13b-plugin-de-service-con-route-terminadora"] = c
c = nueva(); c["consumers"][0]["plugins"] = [{"name": "request-termination", "route": "gateway--simulador-fuera-de-produccion", "config": {"status_code": 418, "trigger": "x-nunca"}}]
rt(c, "gateway--simulador-fuera-de-produccion")["plugins"].insert(0, {"name": "jwt", "config": {"anonymous": "aportaya-identidad", "key_claim_name": "kid"}})
V["r11-13c-plugin-de-consumer-con-route-terminadora"] = c
# 14: R10-08 con la forma CERRADA: 5 segmentos [^/]+ despues del literal, methods para ganarle a la de separadores
c = nueva(); svc(c, "aportes")["routes"].append({"name": "aportes--r11", "paths": [r"~/api/v1(?<camino>/aportes/[^/]+/[^/]+/[^/]+/[^/]+/[^/]+)$"], "methods": ["POST"], "strip_path": False, "regex_priority": 0})
V["r11-14-ajena-cerrada-cinco-segmentos"] = c
c = nueva(); svc(c, "entregas")["routes"].append({"name": "entregas--r11", "paths": [r"~/api/v1(?<camino>/entregas/[^/]+/[^/]+/[^/]+/[^/]+)$"], "methods": ["POST"], "strip_path": False, "regex_priority": 0})
V["r11-14b-ajena-cerrada-vp"] = c
# 15: _format_version 2.1: Kong migra los paths al cargar (~ -> ~~, %XX decodificado)
c = nueva(); c["_format_version"] = "2.1"; V["r11-15-format-2-1"] = c
# 16: alias YAML: la MISMA route como terminadora (routes) y como route de un service
c = nueva(); a = {"name": "alias", "paths": [r"~/api/v1(?<camino>/qr/s[i]mulador(?:/.*)?)$"], "strip_path": False, "regex_priority": 0,
  "plugins": [{"name": "request-termination", "config": {"status_code": 404}}]}
c["routes"].append(a); svc(c, "aportes")["routes"].append(a); V["r11-16-alias-terminadora-y-reenvio"] = c
# 17: healthcheck activo https + headers + sni (camino del generador)
c = nueva(); h = ups(c)["healthchecks"]["active"]; h["headers"] = {"X-Original-URL": ["/qr/s%69mulador/pagos/U"]}; V["r11-17-healthcheck-header-con-marca"] = c
c = nueva(); h = ups(c)["healthchecks"]["active"]; h["headers"] = {"X-Rewrite": ["/r11"]}; h.setdefault("healthy", {})["interval"] = 1; V["r11-17b-healthcheck-header-sin-marca"] = c
for n, c in V.items():
    yaml.safe_dump(c, open(f"{out}/{n}.yml", "w"), sort_keys=False) if n != "r11-16-alias-terminadora-y-reenvio" else yaml.dump(c, open(f"{out}/{n}.yml", "w"), sort_keys=False)
print(len(V), "variantes")
