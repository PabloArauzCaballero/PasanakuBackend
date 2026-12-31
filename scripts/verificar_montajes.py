#!/usr/bin/env python3
"""Ningun montaje relativo nuevo en el compose desplegado: Coolify no copia carpetas del repositorio.

El 2026-12-30 `alarmas` y `grafana` no arrancaron porque Coolify creo carpetas VACIAS donde el compose montaba las del
clon. Lo que un contenedor necesita del repositorio viaja en una imagen que construye el servidor
(despliegue/Dockerfile.esquema). Se admiten SOLO los dos archivos sueltos de abajo, que ya venian desplegandose.

`despliegue/coolify/grafana.yml` no se revisa: es una aplicacion aparte que no esta publicada (despliegue/GRAFANA.md).
"""
import pathlib
import sys

import yaml

RAIZ = pathlib.Path(__file__).resolve().parent.parent
DESPLEGADOS = ["docker-compose.coolify.yml"] + [
    f"despliegue/coolify/{n}.yml" for n in ("backoffice", "movil", "portal-socios", "web")
]
ADMITIDOS = {
    "./despliegue/observabilidad/otel-collector.coolify.yml",
    "./despliegue/observabilidad/prometheus.yml",
}


def origen_de(volumen):
    if isinstance(volumen, dict):
        return str(volumen.get("source", "")) if volumen.get("type") == "bind" else ""
    return str(volumen).split(":", 1)[0]


def fallas(compose, raiz):
    """Los montajes del repositorio que no se admiten, como `servicio: origen`."""
    malas = []
    for servicio, cuerpo in (compose.get("services") or {}).items():
        for volumen in cuerpo.get("volumes") or []:
            origen = origen_de(volumen)
            # Relativo: empieza en `.`, o trae una barra sin ser absoluto ni variable.
            relativo = origen.startswith(".") or ("/" in origen and not origen.startswith(("/", "$")))
            if relativo and not (origen in ADMITIDOS and (raiz / origen).is_file()):
                malas.append(f"{servicio}: {origen}")
    return malas


def self_test():
    def con(volumen):
        return fallas({"services": {"s": {"volumes": [volumen]}}}, RAIZ)

    bien = [
        "datos:/var/lib/x",
        "/var/run/x.sock:/x",
        "./despliegue/observabilidad/prometheus.yml:/etc/p.yml:ro",
        {"type": "volume", "source": "datos", "target": "/x"},
    ]
    mal = [
        "./despliegue/alertas:/alertas:ro",
        "../sql:/sql",
        "despliegue/alertas:/alertas",
        ".:/repo",
        "./despliegue/observabilidad/grafana/desplegado/datasources.yml:/etc/d.yml:ro",
        {"type": "bind", "source": "./despliegue/alertas", "target": "/alertas"},
    ]
    errores = [f"admitido mal: {v}" for v in bien if con(v)] + [f"no lo vio: {v}" for v in mal if not con(v)]
    print("\n".join(errores) or f"self-test: {len(bien)} admitidos y {len(mal)} rechazados")
    return 1 if errores else 0


def main():
    if "--self-test" in sys.argv[1:]:
        return self_test()
    malas = []
    for nombre in DESPLEGADOS:
        compose = yaml.safe_load((RAIZ / nombre).read_text(encoding="utf-8"))
        malas += [f"{nombre} · {f}" for f in fallas(compose, RAIZ)]
    for mala in malas:
        print(f"FALLA montaje relativo que Coolify no copia — {mala}")
    if not malas:
        print(f"montajes: {len(DESPLEGADOS)} compose desplegados sin montajes del repositorio nuevos")
    return 1 if malas else 0


if __name__ == "__main__":
    sys.exit(main())
