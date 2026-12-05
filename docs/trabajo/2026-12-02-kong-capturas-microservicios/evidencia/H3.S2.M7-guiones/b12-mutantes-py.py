"""b12-mutantes-py.py <repo> [P...]: mutantes del modelo del router de scripts/test_generar_gateway.py (punto 4 de B11) y de
la sincronia generador <-> lista blanca. Cada uno: aplica, corre el test, cuenta fallas, restaura el texto original."""
import pathlib, subprocess, sys
repo = pathlib.Path(sys.argv[1]); T = "scripts/test_generar_gateway.py"; L = "despliegue/kong/inyectar.lua"
M = {
 "P1-ganadora-con-regex_priority-crudo": [(T, "        mejor = max(_prioridad_kong(r) for _, r in matchean)\n        ganadoras = [(svc, r) for svc, r in matchean if _prioridad_kong(r) == mejor]",
                                              "        mejor = max(r[\"regex_priority\"] for _, r in matchean)\n        ganadoras = [(svc, r) for svc, r in matchean if r[\"regex_priority\"] == mejor]")],
 "P2-desplazamiento-de-64-bits": [(T, "    x = (int(valor) << (bits & 31)) & 0xFFFFFFFF\n", "    return (int(valor) << bits) & 0xFFFFFFFFFFFFFFFF\n")],
 "P3-suma-en-vez-de-or": [(T, "            | _desplazar_32(min(cabeceras, 255), 52) | _desplazar_32(", "            + _desplazar_32(min(cabeceras, 255), 52) + _desplazar_32(")],
 "P4-ganadora-sin-mirar-methods": [(T, " and (not r.get(\"methods\") or metodo in r[\"methods\"])]", "]")],
 "P5-huella-de-la-guardia-desfasada": [(L, 'local HUELLA_PRE_FUNCTION = "2e8cead5', 'local HUELLA_PRE_FUNCTION = "3e8cead5')],
 "P7-plugin-del-generador-fuera-de-la-lista": [(L, "local PLUGINS_SIN_CAMINO = { jwt = true, ", "local PLUGINS_SIN_CAMINO = { ")],
 "P6-uri-global-de-la-guardia-desfasada": [(L, 'local URI_GLOBAL = "$(uri_captures.camino)"', 'local URI_GLOBAL = "$(uri_captures.otro)"')],
}
for m in (sys.argv[2:] or M):
    originales = {}
    for f, a, b in M[m]:
        p = repo / f; s = originales.setdefault(p, p.read_text())
        actual = p.read_text(); assert actual.count(a) == 1, (m, a); p.write_text(actual.replace(a, b))
    try:
        r = subprocess.run([sys.executable, T], cwd=repo, capture_output=True, text=True)
        resumen = [l for l in r.stderr.splitlines() if l.startswith(("FAIL:", "ERROR:", "Ran ", "OK", "FAILED"))]
        print(f"MUTANTE {m}: exit={r.returncode} :: " + " | ".join(resumen))
    finally:
        for p, s in originales.items(): p.write_text(s)
