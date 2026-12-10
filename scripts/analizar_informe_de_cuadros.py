#!/usr/bin/env python3
"""Analiza un informe de tiempos de cuadro (ms por cuadro, uno por linea o JSON de lista)
y dice si el p95 cumple el umbral. Contrato de H6.S3.M8 (dec5-atlas); la MEDICION real
exige un Android de gama media (regla 65: aqui solo se prueba el analizador).

    python3 scripts/analizar_informe_de_cuadros.py informe.txt [--umbral 16.0]
    python3 scripts/analizar_informe_de_cuadros.py --self-test

Umbral por omision 16.0 ms (60 fps), el mismo que imprime apps/movil/test/rendimiento.
Es un supuesto a confirmar con Pablo, no un parametro con fuente.
"""
import argparse
import json
import math
import sys

UMBRAL_POR_OMISION_MS = 16.0


def parsear(texto):
    texto = texto.strip()
    if not texto:
        raise ValueError("informe vacio")
    try:
        datos = json.loads(texto) if texto.startswith("[") else [float(x) for x in texto.split()]
    except ValueError as e:
        raise ValueError(f"informe ilegible: {e}") from e
    if not datos or any(not isinstance(x, (int, float)) or isinstance(x, bool) or not math.isfinite(x) or x < 0 for x in datos):
        raise ValueError("informe sin cuadros validos (vacio, negativos o no finitos)")
    return [float(x) for x in datos]


def p95(cuadros):
    orden = sorted(cuadros)
    return orden[max(0, math.ceil(0.95 * len(orden)) - 1)]


def cumple(cuadros, umbral=UMBRAL_POR_OMISION_MS):
    return p95(cuadros) <= umbral


def self_test():
    # correcto: p95 bajo el umbral
    assert cumple(parsear("\n".join(["10"] * 100)))
    # limite: p95 EXACTAMENTE igual al umbral cumple; un cuadro mas lento en el p95 no
    assert p95([16.0] * 100) == 16.0 and cumple([16.0] * 100)
    assert not cumple([10.0] * 94 + [16.01] * 6)
    # invalido: vacio, basura, negativos, no finitos
    for malo in ["", "   ", "abc", "[]", "[1, -2]", "[1, NaN]", "[true]"]:
        try:
            parsear(malo)
        except ValueError:
            continue
        raise AssertionError(f"debio rechazar {malo!r}")
    print("self-test OK: correcto 1 · limite 3 · invalido 7")


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("informe", nargs="?")
    ap.add_argument("--umbral", type=float, default=UMBRAL_POR_OMISION_MS)
    ap.add_argument("--self-test", action="store_true")
    a = ap.parse_args()
    if a.self_test:
        self_test()
        sys.exit(0)
    if not a.informe:
        ap.error("falta el informe")
    try:
        c = parsear(open(a.informe, encoding="utf-8").read())
    except (OSError, ValueError) as e:
        print(f"INVALIDO: {e}")
        sys.exit(2)
    print(f"{len(c)} cuadros · p95 {p95(c):.2f} ms · umbral {a.umbral} ms · {'CUMPLE' if cumple(c, a.umbral) else 'NO CUMPLE'}")
    sys.exit(0 if cumple(c, a.umbral) else 1)
