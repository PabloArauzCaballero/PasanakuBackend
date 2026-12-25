#!/usr/bin/env python3
"""Corre CADA consulta de los tableros contra un Prometheus real (E6): el JSON valido no prueba que el panel muestre algo.

    python3 despliegue/observabilidad/grafana/verificar_tableros.py http://127.0.0.1:9090

Sale con 1 si alguna consulta es invalida. Las que no devuelven series se listan: hay que mirarlas y explicarlas, porque puede
ser «no paso nada» o una metrica que no existe.
"""
import json
import pathlib
import sys
import urllib.error
import urllib.parse
import urllib.request

TABLEROS = pathlib.Path(__file__).resolve().parent / "tableros"


def main(url):
    rotas = vacias = total = 0
    for archivo in sorted(TABLEROS.glob("*.json")):
        for panel in json.loads(archivo.read_text(encoding="utf-8"))["panels"]:
            for q in panel.get("targets", []):
                total += 1
                expr = q["expr"].replace("$servicio", ".+").replace("$__rate_interval", "2m")
                try:
                    with urllib.request.urlopen(f"{url}/api/v1/query?" + urllib.parse.urlencode({"query": expr}), timeout=10) as r:
                        n = len(json.load(r)["data"]["result"])
                except urllib.error.HTTPError as e:
                    rotas += 1
                    print(f"ROTA   {archivo.stem} · {panel['title']}: {json.load(e).get('error')}")
                    continue
                vacias += n == 0
                print(f"{'VACIA ' if n == 0 else 'ok    '} {archivo.stem} · {panel['title']} [{q['refId']}]: {n} series")
    print(f"consultas: {total} · rotas: {rotas} · sin series: {vacias}")
    return 1 if rotas else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1].rstrip("/")))
