#!/usr/bin/env python3
"""
Los clientes Dart que usa la app tienen todo su codigo generado (`*.g.dart`), venga de build_runner, de la cache o del artifact.

    python3 -I scripts/ci/clientes_dart_completos.py [--self-test]

Cada archivo con `part 'x.g.dart';` tiene que tener al lado su `x.g.dart`, y no vacio. Los servicios son los que lista
`apps/movil/scripts/generar-clientes.sh`: es la misma lista que genera.
"""
from __future__ import annotations

import pathlib
import re
import sys
import tempfile

RAIZ = pathlib.Path(__file__).resolve().parents[2]
RE_PARTE = re.compile(r"^part '([^']+\.g\.dart)';", re.M)
RE_SERVICIOS = re.compile(r"^for servicio in ([^;]+);", re.M)


def revisar(raiz: pathlib.Path) -> tuple[int, list[str]]:
    """(cuantos se esperaban, errores)."""
    guion = (raiz / "apps/movil/scripts/generar-clientes.sh").read_text(encoding="utf-8")
    servicios = RE_SERVICIOS.search(guion)
    if not servicios:
        return 0, ["generar-clientes.sh ya no tiene la lista «for servicio in …;»: ajusta este control"]
    esperados, errores = 0, []
    for servicio in servicios[1].split():
        lib = raiz / "clientes/dart" / servicio / "lib"
        del_servicio = 0
        for fuente in sorted(lib.rglob("*.dart")):
            for parte in RE_PARTE.findall(fuente.read_text(encoding="utf-8")):
                del_servicio += 1
                generado = fuente.parent / parte
                if not generado.is_file() or generado.stat().st_size == 0:
                    errores.append(f"falta {generado.relative_to(raiz)}")
        if del_servicio == 0:
            errores.append(f"{servicio}: el cliente no tiene ningun modelo con codigo generado")
        esperados += del_servicio
    return esperados, errores


def self_test() -> int:
    malos = 0
    for nombre, contenido, rojo in (("completo", "// ok", False), ("falta", None, True), ("vacio", "", True)):
        with tempfile.TemporaryDirectory() as tmp:
            raiz = pathlib.Path(tmp)
            (raiz / "apps/movil/scripts").mkdir(parents=True)
            (raiz / "apps/movil/scripts/generar-clientes.sh").write_text("for servicio in uno; do\n", encoding="utf-8")
            modelo = raiz / "clientes/dart/uno/lib/src/model"
            modelo.mkdir(parents=True)
            (modelo / "a.dart").write_text("part 'a.g.dart';\n", encoding="utf-8")
            if contenido is not None:
                (modelo / "a.g.dart").write_text(contenido, encoding="utf-8")
            ok = bool(revisar(raiz)[1]) is rojo
        malos += not ok
        print(f"{'ok  ' if ok else 'MAL '} {nombre}")
    return 1 if malos else 0


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        sys.exit(self_test())
    total, fallos = revisar(RAIZ)
    for fallo in fallos[:20]:
        print(f"::error title=Clientes Dart incompletos::{fallo}")
    print(f"{total - len(fallos)} de {total} archivos generados en su lugar")
    sys.exit(1 if fallos else 0)
