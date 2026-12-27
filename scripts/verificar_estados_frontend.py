#!/usr/bin/env python3
"""Regla 95.2: toda pantalla que pide datos por red resuelve cargando / vacío / error.

Una pantalla (archivo fuera de dominio/, nucleo/, *.apoyo.ts, *.pruebas.ts y *.spec.ts) que arma un
`resource(` / `httpResource(` / `rxResource(` tiene que pintarlo con un organismo que resuelve los
cuatro estados (`ap-estado-de-pantalla`, `ap-estado-de-bandeja`, `ap-listado`) o figurar en LISTA_BLANCA
con su razón por escrito. Enumera; no revisa el contenido de cada estado (eso lo hace el spec de la pantalla).

    python3 scripts/verificar_estados_frontend.py [raiz]      (raiz por defecto: apps/backoffice/src/app)
"""
import pathlib
import re
import sys

R = pathlib.Path(__file__).resolve().parent.parent

PIDE_DATOS = re.compile(r"\b(?:rx|http)?[rR]esource\(")
RESUELVE = re.compile(r"ap-estado-de-pantalla|ap-estado-de-bandeja|ap-listado|\bApListado\b|\bApEstadoDe")
EXENTO = re.compile(r"(/dominio/|/nucleo/|\.apoyo\.ts$|\.pruebas\.ts$|\.spec\.ts$)")

#: archivo (relativo a la raíz barrida) -> por qué no pasa por un organismo de estados.
LISTA_BLANCA: dict[str, str] = {}


def estados_sin_resolver(raiz: pathlib.Path) -> list[str]:
    """Pantallas que piden datos y no declaran el organismo de estados (ni están en la lista blanca)."""
    hallazgos = []
    for p in sorted(raiz.rglob("*.ts")):
        rel = p.relative_to(raiz).as_posix()
        if EXENTO.search("/" + rel) or rel in LISTA_BLANCA:
            continue
        texto = p.read_text(encoding="utf-8", errors="ignore")
        if PIDE_DATOS.search(texto) and not RESUELVE.search(texto):
            hallazgos.append(rel)
    return hallazgos


def main() -> int:
    raiz = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else R / "apps/backoffice/src/app"
    if not any(raiz.rglob("*.ts")):
        print(f"  FALLA · no hay pantallas en {raiz}: este control no miró nada")
        return 1
    h = estados_sin_resolver(raiz)
    print(f"  {'OK   ' if not h else 'FALLA'} · pantallas con datos de red resuelven los cuatro estados {h[:5] or ''}")
    return 1 if h else 0


if __name__ == "__main__":
    raise SystemExit(main())
