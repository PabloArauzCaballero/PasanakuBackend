#!/usr/bin/env python3
"""Envoltorio de lanzar.py (ensayo ejec4) que suma servicios fuera de su mapa de puertos (kyc=8094). No modifica lanzar.py.
  python3 lanzar_extra.py kyc [CLAVE=valor ...]
"""
import runpy, sys, pathlib
RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "docs/trabajo/2026-12-01-ejec4-portal-ciclo/ensayo"))
import lanzar
lanzar.PUERTOS.update({"kyc": 8094})
sys.argv = ["lanzar.py"] + sys.argv[1:]
lanzar.main()
