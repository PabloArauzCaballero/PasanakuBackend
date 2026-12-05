"""REV-B6 punto 3: las 8 altas de la tanda 2 + 15 operaciones de contrato AL AZAR (semilla impresa, reproducible)
entre todas las operaciones OpenAPI cuyo prefijo enruta kong.yml; {param} -> UUID sintetico.
Uso: python3 -I legitimas.py <raiz> [semilla]  ->  `TIPO METODO camino servicio`"""
import pathlib, random, re, sys, os
RAIZ = pathlib.Path(sys.argv[1]).resolve(); sys.path.insert(0, str(RAIZ / "scripts"))
import yaml, generar_gateway as gg  # noqa: E401,E402
from modelo import PREFIJOS  # noqa: E402
semilla = int(sys.argv[2]) if len(sys.argv) > 2 else int.from_bytes(os.urandom(4), "big")
print(f"# semilla={semilla}")
U = "00000000-0000-4000-8000-0000000000e6"
ALTAS = [("POST", "/cuentas-bancarias/{cuentaId}/verificacion-operador"), ("GET", "/entregas/mi-cobro"),
         ("GET", "/entregas/{entregaId}"), ("GET", "/desembolsos/estado-de-las-firmas"),
         ("POST", "/desembolsos/{ordenId}/anulacion"), ("POST", "/entregas/{entregaId}/refondeo"),
         ("GET", "/billetera/retiros/{ordenId}"), ("GET", "/reputacion/calificaciones/de-personas")]
sub = lambda c: re.sub(r"\{[^}]+\}", U, c)
for m, c in ALTAS: print("ALTA", m, sub(c), "-")
kong = yaml.safe_load((RAIZ / "despliegue/kong/kong.yml").read_text(encoding="utf-8"))
regex = [(s["name"], re.compile(p[1:].replace("(?<", "(?P<"))) for s in kong["services"] for r in s["routes"] for p in r["paths"]]
todas = []
for s in sorted(PREFIJOS):
    for f in sorted((RAIZ / "servicios" / gg.anfitrion(s)).glob("src/main/resources/openapi/*.yaml")):
        for c, ops in sorted((yaml.safe_load(f.read_text(encoding="utf-8")).get("paths") or {}).items()):
            for m in sorted(o.upper() for o in ops if o in ("get", "post", "put", "patch", "delete")):
                if "simulador" in c or (m, c) in ALTAS: continue
                if any(rx.match(gg.PREFIJO_PUBLICO + sub(c)) for _, rx in regex): todas.append((m, c, gg.anfitrion(s)))
print(f"# universo={len(todas)} operaciones enrutadas por kong.yml")
for m, c, s in random.Random(semilla).sample(todas, 15): print("CONTRATO", m, sub(c), s)
