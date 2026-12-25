"""EJEC-B12 (H3.S2.M7, ronda 3): variantes que REESCRIBEN el camino al upstream y llegan a una ruta solo-TEST sin que
la config diga la marca (`simul`, `verificacion-de-prueba`). Todas parten de kong.desplegado.yml.

  b12-variantes.py <kong.desplegado.yml> <salida-dir> <host:puerto del eco>

Escribe <k>.yml (para la guardia) y <k>-eco.yml (los targets de aportes y entregas apuntan al eco del host).
Ids sinteticos, sin PII."""
import copy, sys, yaml

base, out, eco = sys.argv[1], sys.argv[2], sys.argv[3]
c0 = yaml.safe_load(open(base))
def srv(c, n): return next(s for s in c["services"] if s["name"] == n)
RT_VACIO = {"name": "request-transformer", "config": {}}  # la misma forma que llevan las terminadoras del borde

def r1(c):  # request-transformer de route con replace.uri armado con capturas
    srv(c, "aportes")["routes"].append({"name": "aportes--zz", "paths": ["~/api/v1(?<camino>/zz/(?<a>[^/]+)/(?<b>[^/]+)(?<c>/.*))$"],
        "strip_path": False, "regex_priority": 100,
        "plugins": [{"name": "request-transformer", "config": {"replace": {"uri": "/$(uri_captures.a)/$(uri_captures.b)$(uri_captures.c)"}}}]})
    srv(c, "entregas")["routes"].append({"name": "entregas--zy", "paths": ["~/api/v1(?<camino>/zy/(?<a>[^/]+)/(?<b>[^/]+)(?<c>/.*))$"],
        "strip_path": False, "regex_priority": 100,
        "plugins": [{"name": "request-transformer", "config": {"replace": {"uri": "/$(uri_captures.a)/$(uri_captures.b)$(uri_captures.c)"}}}]})

def r1b(c):  # replace.uri de route con una expresion de la plantilla; el path SI tiene la forma del generador
    srv(c, "aportes")["routes"].append({"name": "aportes--zz1b", "paths": ["~/api/v1(?<camino>/zz1b(?:/.*)?)$"],
        "strip_path": False, "regex_priority": 100,
        "plugins": [{"name": "request-transformer", "config": {"replace": {"uri": '/qr/si$("mul")ador$(uri_captures.camino:sub(6))'}}}]})

def r2(c):  # service.path con %69 ('i'): el texto no dice `simul`
    c["services"].append({"name": "zz-aportes", "protocol": "http", "host": "aportes.upstream", "port": 8080, "path": "/qr/s%69mulador",
        "routes": [{"name": "zz-aportes--x", "paths": ["~/api/v1/zz2"], "strip_path": True, "regex_priority": 100, "plugins": [RT_VACIO]}]})

def r3(c):  # pre-function de route que fija el camino con kong.service.request.set_path (y apaga el request-transformer global)
    codigo = 'kong.service.request.set_path("/qr/si" .. "mulador" .. kong.request.get_path():sub(#"/api/v1/zz3" + 1))'
    srv(c, "aportes")["routes"].append({"name": "aportes--zz3", "paths": ["~/api/v1(?<camino>/zz3(?:/.*)?)$"], "strip_path": False,
        "regex_priority": 100, "plugins": [{"name": "pre-function", "config": {"access": [codigo]}}, RT_VACIO]})

def r4(c):  # la captura `camino` del request-transformer GLOBAL no es el sufijo despues de /api/v1
    srv(c, "entregas")["routes"].append({"name": "entregas--zz4", "paths": ["~/api/v1/zz4(?<camino>/.*)$"], "strip_path": False, "regex_priority": 0})

def r5(c):  # service.path sin la marca + strip_path: el resto del camino lo pone el request
    c["services"].append({"name": "zz-entregas", "protocol": "http", "host": "entregas.upstream", "port": 8080, "path": "/cuentas-bancarias",
        "routes": [{"name": "zz-entregas--x", "paths": ["~/api/v1/zz5"], "strip_path": True, "regex_priority": 100, "plugins": [RT_VACIO]}]})

def r6(c):  # post-function (corre DESPUES del request-transformer global) que cambia ngx.var.upstream_uri
    codigo = 'ngx.var.upstream_uri = "/qr/si" .. "mulador" .. kong.request.get_path():sub(#"/api/v1/zz6" + 1)'
    srv(c, "aportes")["routes"].append({"name": "aportes--zz6", "paths": ["~/api/v1(?<camino>/zz6(?:/.*)?)$"], "strip_path": False,
        "regex_priority": 100, "plugins": [{"name": "post-function", "config": {"access": [codigo]}}]})

def r7(c):  # service.url con camino + path_handling v1
    c["services"].append({"name": "zz-entregas-url", "url": "http://entregas.upstream:8080/cuentas-bancarias/",
        "routes": [{"name": "zz-entregas-url--x", "paths": ["~/api/v1/zz7"], "strip_path": True, "path_handling": "v1",
                    "regex_priority": 100, "plugins": [RT_VACIO]}]})

V = {"r1-replace-uri-capturas": r1, "r1b-replace-uri-expresion": r1b, "r2-service-path-pct69": r2, "r3-pre-function-set-path": r3, "r4-captura-global-no-sufijo": r4,
     "r5-service-path-strip-path": r5, "r6-post-function-upstream-uri": r6, "r7-service-url-path-handling-v1": r7}
for k, f in V.items():
    c = copy.deepcopy(c0); f(c)
    yaml.safe_dump(c, open(f"{out}/{k}.yml", "w"), sort_keys=False)
    for nombre in ("aportes", "entregas"):
        next(u for u in c["upstreams"] if u["name"] == f"{nombre}.upstream")["targets"] = [{"target": eco}]
    yaml.safe_dump(c, open(f"{out}/{k}-eco.yml", "w"), sort_keys=False)
print("ok", len(V))
