#!/usr/bin/env python3
"""
EJ1-N1 · barrido: cada `FOR UPDATE` / `forUpdate()` / `forNoKeyUpdate()` / `forShare()` del codigo de produccion de los
5 servicios del alcance, con la tabla que bloquea y si el rol real del servicio (`svc_<esquema>`) tiene el privilegio
que PostgreSQL exige para ese candado: UPDATE sobre al menos una columna (FOR UPDATE / FOR NO KEY UPDATE / FOR SHARE).

    python3 -I docs/trabajo/2026-12-01-ejec1-dinero-idempotencia/evidencia/barrido_for_update.py \
        [--psql "psql -h 127.0.0.1 -p 5433 -U pasanaku -d pasanaku"]

Solo lee el codigo y el catalogo de la base. Imprime una fila por candado y `SIN PRIVILEGIO: <n>`; exit 1 si n > 0.
"""
import argparse
import pathlib
import re
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[4]
SERVICIOS = {"aportes": "aportes", "garantia": "garantia", "nucleo-financiero": "nucleo_financiero",
             "tarifas": "tarifas", "entregas": "entregas"}
CANDADO = re.compile(r"forUpdate\(\)|forNoKeyUpdate\(\)|forShare\(\)|FOR UPDATE|FOR NO KEY UPDATE|FOR SHARE")
TABLA_DSL = re.compile(r'DSL\.name\("([a-z_]+)",\s*"([a-z_]+)"\)')
TABLA_SQL = re.compile(r"\b(?:FROM|JOIN)\s+([a-z_]+)\.([a-z_]+)", re.I)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--psql", default="psql -h 127.0.0.1 -p 5433 -U pasanaku -d pasanaku")
    a = ap.parse_args()

    hallazgos = []
    for servicio, esquema in SERVICIOS.items():
        for archivo in sorted((RAIZ / "servicios" / servicio / "src/main").rglob("*.java")):
            lineas = archivo.read_text(encoding="utf-8").splitlines()
            for i, linea in enumerate(lineas):
                s = linea.strip()
                if s.startswith(("//", "*", "/*")) or not CANDADO.search(linea):
                    continue
                ventana = "\n".join(lineas[max(0, i - 25): i + 1])
                tablas = TABLA_DSL.findall(ventana) or TABLA_SQL.findall(ventana)
                if not tablas and re.search(r"\bTABLA\b", ventana):
                    # La consulta usa una constante TABLA del archivo: se resuelve con su definicion.
                    m = re.search(r"TABLA\s*=\s*DSL\.table\(DSL\.name\(\"([a-z_]+)\",\s*\"([a-z_]+)\"\)", "\n".join(lineas))
                    tablas = [m.groups()] if m else []
                tabla = ".".join(tablas[-1]) if tablas else "?"
                hallazgos.append((servicio, f"svc_{esquema}", archivo.relative_to(RAIZ), i + 1, tabla))

    sin = 0
    for servicio, rol, archivo, n, tabla in hallazgos:
        if tabla == "?":
            priv = "TABLA NO RESUELTA (revisar a mano)"
            sin += 1
        else:
            r = subprocess.run(a.psql.split() + ["-At", "-c",
                               f"SELECT has_any_column_privilege('{rol}', '{tabla}', 'UPDATE')"],
                               capture_output=True, text=True, check=True).stdout.strip()
            priv = "OK (UPDATE)" if r == "t" else "SIN PRIVILEGIO -> 42501 en produccion"
            sin += r != "t"
        print(f"{servicio:18} {rol:22} {tabla:42} {archivo}:{n}  {priv}")
    print(f"candados: {len(hallazgos)} · SIN PRIVILEGIO: {sin}")
    return 1 if sin else 0


if __name__ == "__main__":
    sys.exit(main())
