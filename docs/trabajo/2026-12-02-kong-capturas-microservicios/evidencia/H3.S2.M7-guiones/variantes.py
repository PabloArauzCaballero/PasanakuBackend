"""EJEC-B11 (H3.S2.M7, ronda 2): Y1/Y2 del revisor y las dos variantes que tambien esquivan su arreglo sugerido
(comparar regex_priority crudo): Y4 = methods (peso de match mayor), Y5 = regex_priority que desborda en el
corrimiento de 32 bits de get_priority (4096 -> maxima; 8192 -> 0)."""
import sys, yaml, copy
base, out, eco = sys.argv[1], sys.argv[2], sys.argv[3]
c0 = yaml.safe_load(open(base))
def srv(c, n): return next(s for s in c["services"] if s["name"] == n)
Y1 = "~/api/v1(?<camino>/cuentas\\-bancarias/[0-9a-f-]{36}/verificaci[o]n\\-de\\-prueba)$"
Y2 = "~/api/v1(?<camino>/qr/s[i]mulador/pagos/[^U/][^/]*)$"
Y1B = Y1.replace("[0-9a-f-]{36}", "[0-689a-f][0-9a-f-]{35}")  # esquiva tambien la sonda con UUID 7d1c...
Y2B = Y2.replace("[^U/][^/]*", "[0-689a-f][^/]*")
def v_y1(c): srv(c, "entregas")["routes"].append({"name": "entregas--extra", "paths": [Y1], "strip_path": False, "regex_priority": 9999}); return "entregas"
def v_y2(c): srv(c, "aportes")["routes"].append({"name": "aportes--extra", "paths": [Y2], "strip_path": False, "regex_priority": 9999}); return "aportes"
def v_y4(c): srv(c, "entregas")["routes"].append({"name": "entregas--extra", "paths": [Y1B], "methods": ["POST"], "strip_path": False, "regex_priority": 0}); return "entregas"
def v_y1b(c): srv(c, "entregas")["routes"].append({"name": "entregas--extra", "paths": [Y1B], "strip_path": False, "regex_priority": 9999}); return "entregas"
def v_y2b(c): srv(c, "aportes")["routes"].append({"name": "aportes--extra", "paths": [Y2B], "strip_path": False, "regex_priority": 9999}); return "aportes"
def v_y5(c):
    for r in c["routes"]:
        if r["name"].endswith("-fuera-de-produccion"): r["regex_priority"] = 8192
    srv(c, "entregas")["routes"].append({"name": "entregas--extra", "paths": [Y1B], "strip_path": False, "regex_priority": 4096}); return "entregas"
for k, f in {"y1": v_y1, "y2": v_y2, "y1b": v_y1b, "y2b": v_y2b, "y4": v_y4, "y5": v_y5}.items():
    c = copy.deepcopy(c0); s = f(c)
    yaml.safe_dump(c, open(f"{out}/{k}.yml", "w"), sort_keys=False)
    for nombre in ("aportes", "entregas"):
        next(u for u in c["upstreams"] if u["name"] == f"{nombre}.upstream")["targets"] = [{"target": eco}]
    yaml.safe_dump(c, open(f"{out}/{k}-eco.yml", "w"), sort_keys=False)
print("ok")
