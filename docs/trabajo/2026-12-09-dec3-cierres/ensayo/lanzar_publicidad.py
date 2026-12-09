#!/usr/bin/env python3
"""Envoltorio de lanzar.py (EJEC-4) que suma `publicidad` (8093) y `kyc` (8094), y regenera el proxy del portal con su prefijo.
    python3 lanzar_publicidad.py publicidad K=V ...   |   python3 lanzar_publicidad.py proxy
No modifica lanzar.py. Local descartable, datos sintéticos."""
import sys, pathlib
sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[2] / '2026-12-01-ejec4-portal-ciclo/ensayo'))
import lanzar
lanzar.PUERTOS['publicidad'] = 8093
lanzar.PUERTOS['kyc'] = 8094
lanzar.PUERTOS.update({'conversaciones': 8095, 'erp': 8096, 'inversiones': 8097})
if sys.argv[1] == 'proxy':
    import generar_proxy  # noqa: F401  (escribe $ENSAYO_DIR/proxy.json al importarse)
else:
    lanzar.main()
