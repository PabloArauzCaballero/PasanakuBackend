"""H3.S4.M5, criterio corregido por el orquestador (ronda 5).

Kong enruta POR PREFIJO al servicio dueno (ADR-060): una operacion dada de baja la rechaza el servicio,
no Kong. Se verifica, contra los TRES artefactos generados desde el modelo.py mezclado:
  ALTA: el camino esta en el contrato del servicio; la route que gana (mayor regex_priority, como el router
        de Kong) es de ese servicio y lleva jwt; si cae bajo RUTAS_SENSIBLES, su rate-limiting por segundo.
  BAJA: el camino no esta en ningun contrato y NINGUNA route lo nombra: gana la route generica del prefijo
        del servicio dueno (su path es exactamente el regex del prefijo de modelo.py).
Uso: python3 -I altas_bajas.py <raiz del repo>
"""
import re
import sys
from pathlib import Path

RAIZ = Path(sys.argv[1]).resolve()
sys.path.insert(0, str(RAIZ / "scripts"))
import yaml  # noqa: E402
import generar_gateway as gg  # noqa: E402
from modelo import PREFIJOS, RUTAS_SENSIBLES  # noqa: E402

U = "00000000-0000-4000-8000-000000000000"
ALTAS = [("entregas", "POST", "/cuentas-bancarias/{cuentaId}/verificacion-operador"),
         ("entregas", "GET", "/entregas/mi-cobro"), ("entregas", "GET", "/entregas/{entregaId}"),
         ("entregas", "GET", "/desembolsos/estado-de-las-firmas"),
         ("entregas", "POST", "/desembolsos/{ordenId}/anulacion"), ("entregas", "POST", "/entregas/{entregaId}/refondeo"),
         ("nucleo_financiero", "GET", "/billetera/retiros/{ordenId}"),
         ("transparencia", "GET", "/reputacion/calificaciones/de-personas")]
BAJAS = [("grupos", "/grupos/{grupoId}/sorteo"), ("grupos", "/grupos/{grupoId}/sorteo/revelacion"),
         ("grupos", "/turnos/permutas"), ("grupos", "/grupos/{grupoId}/cupos/{cupoId}/subastabilidad"),
         ("grupos", "/grupos/{grupoId}/elegibilidad-para-subasta"),
         ("grupos", "/grupos/{grupoId}/cupos/{cupoId}/traspasos-por-subasta")]


def contratos():
    caminos = {}
    for s in sorted(PREFIJOS):
        for c in sorted((RAIZ / "servicios" / gg.anfitrion(s)).glob("src/main/resources/openapi/*.yaml")):
            for camino, ops in (yaml.safe_load(c.read_text(encoding="utf-8")).get("paths") or {}).items():
                caminos.setdefault(camino, []).append((s, sorted(m.upper() for m in ops if m in ("get", "post", "put", "patch", "delete"))))
    return caminos


def coincide(route, url):
    for p in route["paths"]:
        rx = p[1:].replace("(?<camino>", "(?P<camino>")
        if re.match(rx.replace("(?i)", ""), url, re.I if "(?i)" in rx else 0):
            return True
    return False


def ganadora(config, url):
    cands = [(s["name"], r) for s in config["services"] for r in s["routes"]] + [(None, r) for r in config["routes"]]
    m = [(s, r) for s, r in cands if coincide(r, url)]
    mejor = max(r["regex_priority"] for _, r in m)
    g = [(s, r) for s, r in m if r["regex_priority"] == mejor]
    assert len(g) == 1, (url, [r["name"] for _, r in g])
    return g[0]


fallas = 0
cat = contratos()
for nombre, _ in gg.SALIDAS:
    config = gg.configuracion(nombre)
    print(f"## {nombre}")
    for svc, metodo, camino in ALTAS:
        url = gg.PREFIJO_PUBLICO + re.sub(r"\{[^}]+\}", U, camino)
        en = cat.get(camino, [])
        s, r = ganadora(config, url)
        plugins = {p["name"]: p for p in r.get("plugins", [])}
        ok = any(x == svc and metodo in ms for x, ms in en) and s == gg.anfitrion(svc) and "jwt" in plugins
        sensible = gg._bajo_sensible(svc, camino)
        if sensible:
            ok = ok and plugins.get("rate-limiting", {}).get("config", {}).get("second") == gg.LIMITE_SENSIBLE_POR_SEGUNDO
        fallas += not ok
        print(f"{'PASS' if ok else 'FAIL'} ALTA {metodo:5} {camino:55} route={r['name']} plugins={sorted(plugins)}"
              + (f" sensible: rate-limiting {plugins.get('rate-limiting', {}).get('config', {}).get('second')}/s" if sensible else ""))
    for svc, camino in BAJAS:
        url = gg.PREFIJO_PUBLICO + re.sub(r"\{[^}]+\}", U, camino)
        s, r = ganadora(config, url)
        prefijos = {gg._regex_prefijo(p) for p in PREFIJOS[svc]}
        # Ruta explicita = cualquier route (de cualquier prioridad) que matchee la URL y no sea un prefijo de modelo.py.
        todos_prefijos = {gg._regex_prefijo(p) for ps in PREFIJOS.values() for p in ps}
        cands = [r for sv in config["services"] for r in sv["routes"]] + list(config["routes"])
        nombrada = [r["name"] for r in cands if coincide(r, url) and not set(r["paths"]) <= todos_prefijos]
        ok = camino not in cat and s == gg.anfitrion(svc) and set(r["paths"]) <= prefijos and not nombrada
        fallas += not ok
        print(f"{'PASS' if ok else 'FAIL'} BAJA {camino:61} contrato={'NO ESTA' if camino not in cat else cat[camino]} "
              f"route={r['name']} paths={r['paths']} rutas_explicitas={nombrada}")
print(f"fallas={fallas}")
sys.exit(1 if fallas else 0)
