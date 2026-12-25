#!/usr/bin/env python3
"""H2.S2.M4 (EJEC-E4): reescribe las referencias vivas a las rutas que movio este PR.

Uso (desde la raiz del repo):
    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S2.M4-reescribir.py [--aplicar]

Sin --aplicar solo cuenta. Recorre `git ls-files` (texto) y deja afuera lo que no se reescribe:
docs historicos (`docs/trabajo/**`, `docs/evidencia/**`, toda `*/evidencia/*` y la foto con SHA de
`docs/auditoria-recursos/01-comparacion-archivos.md`), `sql/` y `seeders/` (no se mueven en este PR y
sus coincidencias son evidencia de OTROS trabajos), y este mismo trabajo.

Solo reescribe rutas ancladas en la raiz (no precedidas por `/`, letra, `.`, `_` o `-`):
    planes/            -> docs/planes/
    entregables/       -> docs/entregables/
    evidencia/<n>      -> docs/evidencia/<n>   (<n> = las entradas de primer nivel de la vieja evidencia/;
                                                `evidencia/` a secas casi siempre es la de un trabajo)
    evidencia/**       -> docs/evidencia/**
    PROGRESO.md, PENDIENTES.md -> docs/...
    carga/k6           -> infra/carga/k6        (carga/ suelto es la palabra «carga», p. ej. carga/vacio/error)
    tools/extraer_anexos -> herramientas/extraer_anexos (tools/ suelto aparece en skills de terceros)
    bd/                -> infra/bd/
Los casos con variable, relativos o por nombre suelto se reescriben a mano (ver E.md).
"""
import pathlib
import re
import subprocess
import sys

RAIZ = pathlib.Path(subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip())
FUERA = ("docs/trabajo/", "docs/evidencia/", "sql/", "seeders/",
         # Foto fechada con SHA-256 y bytes por ruta: reescribirla la falsearia (es medicion, no prosa).
         "docs/auditoria-recursos/01-comparacion-archivos.md")


def fuera(ruta):
    """Docs historicos, salidas literales de otros trabajos (`*/evidencia/*`) y lo que no se mueve."""
    return ruta.startswith(FUERA) or "/evidencia/" in ruta
NOMBRES = sorted(p.name for p in (RAIZ / "docs/evidencia").iterdir())
G = r"(?<![/\\\w.-])"  # tampoco tras `\` (ruta de Windows, `.\docs\PROGRESO.md`)
REGLAS = [
    (re.compile(G + r"planes/"), "docs/planes/"),
    (re.compile(G + r"entregables/"), "docs/entregables/"),
    (re.compile(G + r"evidencia/(" + "|".join(map(re.escape, NOMBRES)) + r")(?![\w.-])"), r"docs/evidencia/\1"),
    (re.compile(G + r"evidencia/\*\*"), "docs/evidencia/**"),
    (re.compile(G + r"(PROGRESO|PENDIENTES)\.md"), r"docs/\1.md"),
    (re.compile(G + r"carga/k6"), "infra/carga/k6"),
    (re.compile(G + r"tools/extraer_anexos"), "herramientas/extraer_anexos"),
    (re.compile(G + r"bd/"), "infra/bd/"),
]


def main():
    aplicar = "--aplicar" in sys.argv
    total = archivos = 0
    for ruta in subprocess.check_output(["git", "ls-files", "-z"], cwd=RAIZ).decode().split("\0"):
        if not ruta or fuera(ruta):
            continue
        p = RAIZ / ruta
        if p.is_symlink() or not p.is_file():
            continue
        try:
            texto = p.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue
        nuevo, n = texto, 0
        for rx, rep in REGLAS:
            nuevo, k = rx.subn(rep, nuevo)
            n += k
        if n:
            total += n
            archivos += 1
            print(f"{n:4d}  {ruta}")
            if aplicar:
                p.write_text(nuevo, encoding="utf-8")
    print(f"TOTAL: {total} reemplazos en {archivos} archivos ({'aplicado' if aplicar else 'en seco'})")


if __name__ == "__main__":
    main()
