#!/usr/bin/env python3
"""
Que cada modulo exigido haya ejecutado de verdad alguna prueba de punta a punta.

    ./gradlew :servicios:nucleo-financiero:e2eTest
    python3 -I scripts/ci/e2e_ejecutadas.py :servicios:nucleo-financiero
    python3 -I scripts/ci/e2e_ejecutadas.py --self-test

Un modulo sin ninguna `*E2ETest` da NO-SOURCE y Gradle sale verde: asi tiene que ser en `./gradlew e2eTest`, que pasa por
modulos que no las tienen, pero no donde el control existe para correrlas. Aca se cuentan los reportes de los modulos que se
nombran. Da rojo si falta el reporte, si no se puede leer, si dice cero pruebas o si todas quedaron omitidas.
"""
from __future__ import annotations

import pathlib
import sys
import tempfile
import xml.etree.ElementTree as ET

RAIZ = pathlib.Path(__file__).resolve().parents[2]


def ejecutadas(raiz: pathlib.Path, modulo: str) -> int:
    """Las que corrieron: las omitidas no cuentan. Se cuentan los casos, no el total que el reporte dice tener."""
    carpeta = raiz.joinpath(*modulo.strip(":").split(":"), "build", "test-results", "e2eTest")
    casos = [caso for reporte in carpeta.glob("*.xml") for caso in ET.parse(reporte).iter("testcase")]
    return sum(1 for caso in casos if caso.find("skipped") is None)


def revisar(raiz: pathlib.Path, modulos: list[str]) -> int:
    mal = 0
    for modulo in modulos:
        try:
            cuantas = ejecutadas(raiz, modulo)
            detalle = f"{cuantas} prueba(s) de punta a punta ejecutada(s)"
        except ET.ParseError as error:
            cuantas, detalle = 0, f"reporte ilegible ({error})"
        mal += cuantas == 0
        print(f"{'ok  ' if cuantas else 'MAL '} {modulo}: {detalle}")
    return 1 if mal or not modulos else 0


def self_test() -> int:
    paso, omitida = '<testcase name="a"/>', '<testcase name="b"><skipped/></testcase>'
    bien = {":servicios:uno": [paso], ":plataforma:dos": [paso, omitida]}
    casos = [
        ("los dos modulos ejecutaron", bien, True),
        ("un modulo sin reporte (NO-SOURCE)", {":servicios:uno": [paso]}, False),
        ("un reporte con cero pruebas", {**bien, ":plataforma:dos": [""]}, False),
        ("todas omitidas", {**bien, ":plataforma:dos": [omitida, omitida]}, False),
        ("un reporte cortado", {**bien, ":plataforma:dos": ["<testcase"]}, False),
        ("ningun modulo tiene reporte", {}, False),
    ]
    mal = 0
    for nombre, reportes, esperado in casos:
        with tempfile.TemporaryDirectory() as carpeta:
            raiz = pathlib.Path(carpeta)
            for modulo, contenidos in reportes.items():
                destino = raiz.joinpath(*modulo.strip(":").split(":"), "build", "test-results", "e2eTest")
                destino.mkdir(parents=True)
                for i, contenido in enumerate(contenidos):
                    (destino / f"TEST-{i}.xml").write_text(f'<testsuite tests="9">{contenido}</testsuite>', encoding="utf-8")
            acerto = (revisar(raiz, list(bien)) == 0) == esperado
        mal += not acerto
        print(f"{'PASS' if acerto else 'FAIL'} {nombre}")
    sin_modulos = revisar(RAIZ, []) == 1
    print(f"{'PASS' if sin_modulos else 'FAIL'} sin nombrar modulos no da verde")
    return 1 if mal or not sin_modulos else 0


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        sys.exit(self_test())
    sys.exit(revisar(RAIZ, sys.argv[1:]))
