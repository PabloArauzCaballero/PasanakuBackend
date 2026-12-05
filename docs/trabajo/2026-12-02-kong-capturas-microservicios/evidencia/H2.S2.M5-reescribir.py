#!/usr/bin/env python3
"""H2.S2.M5 (EJEC-E5): reescribe las referencias vivas a `seeders/` -> `infra/seeders/`.

Uso (desde la raiz del repo):
    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H2.S2.M5-reescribir.py [--aplicar]

Sin --aplicar solo cuenta. Mismo recorte que H2.S2.M4-reescribir.py (EJEC-E4): recorre `git ls-files`
(texto) y deja afuera los docs historicos (`docs/trabajo/**`, `docs/evidencia/**`, toda `*/evidencia/*` y la
foto con SHA de `docs/auditoria-recursos/01-comparacion-archivos.md`).

Solo reescribe `seeders/` anclado en la raiz (no precedido por `/`, `\\`, letra, digito, `.`, `_` o `-`).
Los casos por nombre suelto (`Path.of("seeders", …)`, `RAIZ / "seeders" / …`, `.dockerignore`) van a mano.
El SQL generado (`sql/60_semillas`, `sql/61_dev`, `sql/62_volumen` y los bloques SQL-GENERADO de
`despliegue/ensayos/*.sh`) se reescribe aca y despues se comprueba con `scripts/generar_semillas.py` sin deriva.
"""
import pathlib
import re
import subprocess
import sys

RAIZ = pathlib.Path(subprocess.check_output(["git", "rev-parse", "--show-toplevel"], text=True).strip())
FUERA = ("docs/trabajo/", "docs/evidencia/", "docs/auditoria-recursos/01-comparacion-archivos.md")
REGLA = re.compile(r"(?<![/\\\w.-])seeders/")


def fuera(ruta):
    return ruta.startswith(FUERA) or "/evidencia/" in ruta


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
        nuevo, n = REGLA.subn("infra/seeders/", texto)
        if n:
            total += n
            archivos += 1
            print(f"{n:4d}  {ruta}")
            if aplicar:
                p.write_text(nuevo, encoding="utf-8")
    print(f"TOTAL: {total} reemplazos en {archivos} archivos ({'aplicado' if aplicar else 'en seco'})")


if __name__ == "__main__":
    main()
