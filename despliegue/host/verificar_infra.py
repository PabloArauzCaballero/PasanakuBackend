#!/usr/bin/env python3
"""Falla si un servicio del compose de infraestructura queda sin politica de reinicio o sin healthcheck.

    python3 despliegue/host/verificar_infra.py [archivo ...]     # por omision, infra-compose.yml

Motivo: el 2026-12-24 `aportaya-kafka` estaba con restart=no y nadie lo sabia. Exige PyYAML.
"""

import pathlib
import sys

import yaml

PREDETERMINADO = pathlib.Path(__file__).resolve().parent / "infra-compose.yml"


def fallos(documento):
    """Lista de `servicio: que le falta`. Un compose sin servicios tambien es un fallo."""
    servicios = (documento or {}).get("services") or {}
    if not servicios:
        return ["el archivo no declara servicios"]
    encontrados = []
    for nombre, servicio in servicios.items():
        if servicio.get("restart") != "unless-stopped":
            encontrados.append(f"{nombre}: restart debe ser unless-stopped (es {servicio.get('restart')!r})")
        prueba = (servicio.get("healthcheck") or {}).get("test")
        if not prueba or prueba in ("NONE", ["NONE"]) or (servicio.get("healthcheck") or {}).get("disable"):
            encontrados.append(f"{nombre}: sin healthcheck")
    return encontrados


def main(argumentos):
    total = 0
    for ruta in [pathlib.Path(a) for a in argumentos] or [PREDETERMINADO]:
        encontrados = fallos(yaml.safe_load(ruta.read_text(encoding="utf-8")))
        for f in encontrados:
            print(f"{ruta.name}: {f}")
        total += len(encontrados)
    print(f"{total} fallo(s)")
    return 1 if total else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
