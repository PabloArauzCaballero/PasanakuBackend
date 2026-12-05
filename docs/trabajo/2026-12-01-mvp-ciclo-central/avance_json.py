#!/usr/bin/env python3
"""Genera avance.json (filas por microtarea) desde la tabla de microtareas del PLAN.md.

Columnas esperadas: | ID | Paso | Superficie | Microtarea | CA | DoD | Estado |
Uso: python3 avance_json.py PLAN.md > avance.json
"""
import json, re, sys
from datetime import datetime, timezone

filas = []
for linea in open(sys.argv[1], encoding="utf-8"):
    celdas = [c.strip() for c in linea.strip().strip("|").split("|")]
    if len(celdas) == 7 and re.match(r"^H\d+\.S\d+\.M\d+$", celdas[0]):
        id_, paso, sup, micro, _ca, _dod, estado = celdas
        filas.append({"id": id_, "paso": paso, "superficie": sup, "microtarea": micro,
                      "estado": estado.strip("`*"), "hecho": 1 if estado.strip("`*") == "HECHO" else 0})
print(json.dumps({"rows": filas, "meta": [
    {"label": "Generado", "value": datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")},
    {"label": "Origen", "value": "docs/trabajo/2026-12-01-mvp-ciclo-central/PLAN.md (rama claude/nice-mayer-29szbv)"}]},
    ensure_ascii=False, indent=1))
