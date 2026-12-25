"""Rutas legitimas para el banco B8: las 8 altas de la tanda 2 (las mismas de banco-b7/altas_bajas.py) y un
muestreo DETERMINISTA de 10 rutas de los contratos OpenAPI (una de cada N, en orden), {param} -> UUID sintetico.
Uso: python3 -I legitimas.py <raiz del repo>   Salida: `TIPO METODO camino` por linea."""
import pathlib, re, sys
RAIZ = pathlib.Path(sys.argv[1]).resolve()
sys.path.insert(0, str(RAIZ / "scripts"))
import yaml  # noqa: E402
import generar_gateway as gg  # noqa: E402
from modelo import PREFIJOS  # noqa: E402
U = "00000000-0000-4000-8000-000000000000"
ALTAS = [("POST", "/cuentas-bancarias/{cuentaId}/verificacion-operador"), ("GET", "/entregas/mi-cobro"),
         ("GET", "/entregas/{entregaId}"), ("GET", "/desembolsos/estado-de-las-firmas"),
         ("POST", "/desembolsos/{ordenId}/anulacion"), ("POST", "/entregas/{entregaId}/refondeo"),
         ("GET", "/billetera/retiros/{ordenId}"), ("GET", "/reputacion/calificaciones/de-personas")]
sub = lambda c: re.sub(r"\{[^}]+\}", U, c)
for metodo, camino in ALTAS:
    print("ALTA", metodo, sub(camino))
todas = []
for s in sorted(PREFIJOS):
    for c in sorted((RAIZ / "servicios" / gg.anfitrion(s)).glob("src/main/resources/openapi/*.yaml")):
        for camino, ops in sorted((yaml.safe_load(c.read_text(encoding="utf-8")).get("paths") or {}).items()):
            ms = sorted(m.upper() for m in ops if m in ("get", "post", "put", "patch", "delete"))
            if ms and "simulador" not in camino and camino not in dict((c2, 0) for _, c2 in ALTAS):
                todas.append((s, ms[0], camino))
paso = len(todas) // 10
for s, metodo, camino in todas[paso // 2::paso][:10]:
    print("CONTRATO", metodo, sub(camino), s)
