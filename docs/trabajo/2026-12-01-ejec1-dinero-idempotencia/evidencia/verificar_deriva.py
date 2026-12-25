#!/usr/bin/env python3
"""
Deriva modelo (docs/entidades/*.puml) <-> base aplicada, para los esquemas de este trabajo (regla 97.2).

    python3 -I docs/trabajo/2026-12-01-ejec1-dinero-idempotencia/evidencia/verificar_deriva.py \
        [--esquemas aportes,garantia,...] [--psql "psql -h 127.0.0.1 -p 5433 -U pasanaku -d pasanaku"]

Verifica, por tabla del modelo cuyo esquema esta en alcance:
  1. tabla ausente en la base;
  2. columna del modelo ausente en la base;
  3. columna de la base que el modelo no declara;
  4. nulabilidad divergente (modelo <<NULL>> vs is_nullable).
Ademas, para las tablas con escritor tocado en este trabajo, que toda columna NOT NULL sin DEFAULT
este mapeada en su INSERT (columna obligatoria no mapeada por el codigo).
Imprime cada divergencia y termina con `DERIVA: <n>` y codigo 1 si n > 0.
Solo lee: modelo, codigo y catalogo de la base.
"""
import argparse
import pathlib
import re
import subprocess
import sys

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import os  # noqa: E402

os.chdir(RAIZ)
from modelo import cargar, esquema_de  # noqa: E402

ESCRITORES = {
    ("tarifas", "devolucion_comision"):
        "servicios/tarifas/src/main/java/bo/aportaya/tarifas/infraestructura/DevolucionRepositorio.java",
    ("garantia", "movimiento_fondo"):
        "servicios/garantia/src/main/java/bo/aportaya/garantia/infraestructura/FondoRepositorio.java",
    ("aportes", "reembolso"):
        "servicios/aportes/src/main/java/bo/aportaya/aportes/infraestructura/PagoRepositorio.java",
}


def consultar(psql, sql):
    salida = subprocess.run(psql.split() + ["-At", "-F", "|", "-c", sql], capture_output=True, text=True, check=True)
    return [l.split("|") for l in salida.stdout.splitlines() if l]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--esquemas", default="aportes,garantia,nucleo_financiero,tarifas,entregas")
    ap.add_argument("--psql", default="psql -h 127.0.0.1 -p 5433 -U pasanaku -d pasanaku")
    a = ap.parse_args()
    esquemas = a.esquemas.split(",")

    mods, _, _ = cargar()
    modelo = {}
    for k, d in mods.items():
        for e in d["entidades"].values():
            esq = esquema_de(e["tabla"], k)
            if esq in esquemas:
                modelo[(esq, e["tabla"])] = {c["nombre"]: c for c in e["cols"]}

    filas = consultar(a.psql, "SELECT table_schema, table_name, column_name, is_nullable, "
                              "COALESCE(column_default,''), is_generated FROM information_schema.columns "
                              "WHERE table_schema IN (" + ",".join(f"'{e}'" for e in esquemas) + ")")
    base = {}
    for esq, tabla, col, nulo, defecto, generada in filas:
        base.setdefault((esq, tabla), {})[col] = (nulo == "YES", defecto, generada == "ALWAYS")

    deriva, omitidas = [], []
    for (esq, tabla), cols in sorted(modelo.items()):
        if (esq, tabla) not in base:
            deriva.append(f"TABLA AUSENTE        {esq}.{tabla}")
            continue
        enbase = base[(esq, tabla)]
        for n, c in cols.items():
            if n not in enbase:
                deriva.append(f"COLUMNA AUSENTE      {esq}.{tabla}.{n}")
            elif c["generated"] and enbase[n][2]:
                # GENERATED ALWAYS: PostgreSQL la informa anulable aunque se derive de columnas NOT NULL; la
                # nulabilidad no se declara sobre ella. Se lista para que la omision sea visible, no silenciosa.
                omitidas.append(f"OMITIDA (GENERATED)  {esq}.{tabla}.{n}")
            elif c["nulo"] != enbase[n][0]:
                deriva.append(f"NULABILIDAD          {esq}.{tabla}.{n}: modelo NULL={c['nulo']} base NULL={enbase[n][0]}")
        for n in enbase:
            if n not in cols:
                deriva.append(f"COLUMNA NO MODELADA  {esq}.{tabla}.{n}")

    for (esq, tabla), archivo in ESCRITORES.items():
        codigo = (RAIZ / archivo).read_text(encoding="utf-8")
        for n, (nulo, defecto, generada) in base.get((esq, tabla), {}).items():
            if not nulo and not defecto and not generada and not re.search(rf'"{n}"', codigo):
                deriva.append(f"OBLIGATORIA SIN MAPEO {esq}.{tabla}.{n} (no aparece en {archivo})")

    print(f"tablas del modelo en alcance: {len(modelo)} · esquemas: {', '.join(esquemas)}")
    for o in omitidas:
        print(o)
    for d in deriva:
        print(d)
    print(f"DERIVA: {len(deriva)}")
    return 1 if deriva else 0


if __name__ == "__main__":
    sys.exit(main())
