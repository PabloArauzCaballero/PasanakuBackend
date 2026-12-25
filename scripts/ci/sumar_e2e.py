#!/usr/bin/env python3
"""
Las tres partes de los E2E del backoffice suman la suite entera, o rojo.

    python3 scripts/ci/sumar_e2e.py <carpeta>     (busca parte-1.json, parte-2.json, parte-3.json y los lista.json)
    python3 scripts/ci/sumar_e2e.py --self-test

`lista.json` es lo que Playwright ve sin partir (`--list`); `parte-<n>.json`, lo que corrio cada parte. Se compara prueba por
prueba y no solo la cantidad: una que falta y otra repetida darian el mismo total. Da rojo si falta una parte, si una parte
vino vacia, si dos partes ven listas distintas, si una prueba falta, sobra o corrio dos veces, y si alguna fallo.
"""
from __future__ import annotations

import json
import pathlib
import sys
import tempfile

PARTES = 3


def pruebas(informe: dict) -> dict[str, dict]:
    """id -> {titulo, estado} de cada prueba del informe JSON de Playwright."""
    salida: dict[str, dict] = {}

    def recorrer(suite: dict) -> None:
        for spec in suite.get("specs", []):
            for prueba in spec["tests"]:
                clave = f"{spec['id']}·{prueba.get('projectId', '')}"
                salida[clave] = {"titulo": f"{spec['file']} › {spec['title']}", "estado": prueba["status"],
                                 "corridas": len(prueba.get("results", []))}
        for hija in suite.get("suites", []):
            recorrer(hija)

    for suite in informe.get("suites", []):
        recorrer(suite)
    return salida


def revisar(carpeta: pathlib.Path) -> tuple[list[str], list[str]]:
    """(errores, resumen)."""
    errores: list[str] = []
    resumen: list[str] = []
    listas = [pruebas(json.loads(p.read_text(encoding="utf-8"))) for p in sorted(carpeta.rglob("lista.json"))]
    if len(listas) != PARTES:
        errores.append(f"se esperaban {PARTES} lista.json y hay {len(listas)}")
    if not listas or not listas[0]:
        return errores + ["Playwright no listo ninguna prueba"], resumen
    if any(set(otra) != set(listas[0]) for otra in listas[1:]):
        errores.append("las partes no vieron la misma lista de pruebas")
    esperadas = listas[0]

    vistas: dict[str, int] = {}
    for n in range(1, PARTES + 1):
        archivos = list(carpeta.rglob(f"parte-{n}.json"))
        if len(archivos) != 1:
            errores.append(f"parte {n}: se esperaba un resultado y hay {len(archivos)}")
            continue
        informe = json.loads(archivos[0].read_text(encoding="utf-8"))
        corrio = pruebas(informe)
        if not corrio:
            errores.append(f"parte {n}: no corrio ninguna prueba")
        for error in informe.get("errors", []):
            errores.append(f"parte {n}: {error.get('message', 'error de Playwright')[:200]}")
        for clave, p in corrio.items():
            if clave in vistas:
                errores.append(f"corrio dos veces (partes {vistas[clave]} y {n}): {p['titulo']}")
            vistas[clave] = n
            if clave not in esperadas:
                errores.append(f"parte {n}: corrio una prueba que no esta en la lista: {p['titulo']}")
            if p["estado"] == "unexpected":
                errores.append(f"parte {n}: fallo: {p['titulo']}")
            elif p["estado"] == "flaky":
                resumen.append(f"AVISO parte {n}: paso recien al reintentar: {p['titulo']}")
            elif p["estado"] == "skipped":
                resumen.append(f"AVISO parte {n}: se salteo sola: {p['titulo']}")
            elif p["corridas"] == 0:
                errores.append(f"parte {n}: figura sin haber corrido: {p['titulo']}")
        resumen.append(f"parte {n}: {len(corrio)} pruebas")
    for clave in esperadas:
        if clave not in vistas:
            errores.append(f"no corrio en ninguna parte: {esperadas[clave]['titulo']}")
    resumen.append(f"suma {len(vistas)} · lista de Playwright {len(esperadas)}")
    return errores, resumen


def _informe(estados: dict[str, str], corridas: int = 1) -> str:
    specs = [{"id": i, "file": "a.e2e.ts", "title": i,
              "tests": [{"projectId": "chromium", "status": e, "results": [{}] * corridas}]} for i, e in estados.items()]
    # Mitad arriba y mitad en un `describe`: el informe real anida.
    return json.dumps({"errors": [], "suites": [{"specs": specs[:1], "suites": [{"specs": specs[1:]}]}]})


def self_test() -> int:
    bien = {1: {"a": "expected"}, 2: {"b": "expected", "c": "expected"}, 3: {"d": "expected"}}
    casos: list[tuple[str, dict, dict, str | None]] = [
        ("completa", bien, {}, None),
        ("falta un corredor", {1: bien[1], 2: bien[2]}, {}, "parte 3: se esperaba un resultado"),
        ("corredor vacio", {**bien, 3: {}}, {}, "parte 3: no corrio ninguna"),
        ("falta una prueba", {**bien, 2: {"b": "expected"}}, {}, "no corrio en ninguna parte: a.e2e.ts › c"),
        ("una falta y otra repetida, mismo total", {**bien, 2: {"b": "expected", "a": "expected"}}, {}, "corrio dos veces"),
        ("una fallo", {**bien, 1: {"a": "unexpected"}}, {}, "fallo: a.e2e.ts › a"),
        ("una que nadie listo", {**bien, 1: {"a": "expected", "z": "expected"}}, {}, "no esta en la lista"),
        ("listas distintas", bien, {3: {"a": "skipped"}}, "no vieron la misma lista"),
    ]
    malos = 0
    for nombre, partes, listas, esperado in casos:
        with tempfile.TemporaryDirectory() as tmp:
            raiz = pathlib.Path(tmp)
            for n in range(1, PARTES + 1):
                (raiz / f"p{n}").mkdir()
                if n in partes:
                    (raiz / f"p{n}" / f"parte-{n}.json").write_text(_informe(partes[n]), encoding="utf-8")
                    lista = listas.get(n, dict.fromkeys("abcd", "skipped"))
                    (raiz / f"p{n}" / "lista.json").write_text(_informe(lista, 0), encoding="utf-8")
            errores, _ = revisar(raiz)
        ok = not errores if esperado is None else any(esperado in e for e in errores)
        malos += not ok
        print(f"{'ok  ' if ok else 'MAL '} {nombre}" + ("" if ok else f" -> {errores}"))
    print(f"{len(casos) - malos}/{len(casos)}")
    return 1 if malos else 0


def main(argumentos: list[str]) -> int:
    if argumentos == ["--self-test"]:
        return self_test()
    if len(argumentos) != 1:
        print(__doc__)
        return 2
    errores, resumen = revisar(pathlib.Path(argumentos[0]))
    print("\n".join(resumen))
    for error in errores:
        print(f"::error title=E2E del backoffice::{error}")
    print("ROJO" if errores else "OK · corrio la suite entera, una vez cada prueba")
    return 1 if errores else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
