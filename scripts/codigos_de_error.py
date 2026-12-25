"""
Un código de error publicado no cambia de significado: el cliente decide con él.

Junta el nombre que cada `AP-CU<NN>-<nn>` lleva en los contratos (`AP-CU13-12 NOMBRE_ASI`, en un comentario) y en las fichas de
caso de uso (`NOMBRE_ASI: 'AP-CU13-12'`). Dos nombres para el mismo código es una falla. Git no la ve: si dos ramas toman el mismo
número en lugares distintos del archivo, se unen sin choque (pasó con AP-CU13-12 el 2026-12-25).

Los que ya tenían dos nombres están en `docs/auditoria-produccion/codigos-con-dos-nombres.json`. La lista solo se achica.
Lo corre `verificar_criterios.py`.
"""
from __future__ import annotations

import json
import pathlib
import re

RAIZ = pathlib.Path(__file__).resolve().parent.parent
CONOCIDOS = RAIZ / "docs" / "auditoria-produccion" / "codigos-con-dos-nombres.json"
EN_CONTRATO = re.compile(r"(AP-CU\d+-\d+)\s+(?:·\s+)?([A-Z][A-Z0-9]*(?:_[A-Z0-9]+)+)\b")
EN_FICHA = re.compile(r"\b([A-Z][A-Z0-9_]+):\s*'(AP-CU\d+-\d+)'")


def nombres(contratos: list[str], fichas: list[str]) -> dict[str, set[str]]:
    vistos: dict[str, set[str]] = {}
    for texto in contratos:
        for codigo, nombre in EN_CONTRATO.findall(texto):
            vistos.setdefault(codigo, set()).add(nombre)
    for texto in fichas:
        for nombre, codigo in EN_FICHA.findall(texto):
            vistos.setdefault(codigo, set()).add(nombre)
    return vistos


def repetidos(vistos: dict[str, set[str]], conocidos: dict[str, list[str]]) -> list[str]:
    """Los códigos con más de un nombre, salvo los conocidos con esos mismos nombres (o menos)."""
    return [
        f"{codigo}: un código, dos significados — {', '.join(sorted(n))}"
        for codigo, n in sorted(vistos.items())
        if len(n) > 1 and not n <= set(conocidos.get(codigo, []))
    ]


def fallas() -> list[str]:
    contratos = [p.read_text(encoding="utf-8") for p in RAIZ.glob("servicios/*/src/main/resources/openapi/*.yaml")]
    fichas = [p.read_text(encoding="utf-8") for p in (RAIZ / "docs" / "CasosDeUso").glob("CU-*.md")]
    return repetidos(nombres(contratos, fichas), json.loads(CONOCIDOS.read_text(encoding="utf-8")))
