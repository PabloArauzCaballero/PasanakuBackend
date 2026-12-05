"""Mutantes de las invariantes R-PUB-10/11 (R0 #613, hallazgo 5).

Cada mutante toma la definición REAL de la función o restricción en la base (pg_get_functiondef), le
quita o le afloja exactamente un control, lo aplica dentro de una transacción y corre
`h1-invariantes.sql` adentro: su ROLLBACK final revierte el mutante. Un mutante muere si la suite
da al menos un FAIL. M1–M7 son los del veredicto R0; M8–M12 cubren los controles agregados por R0.

Uso (PostgreSQL con el esquema aplicado y la semilla de dev):
    PGHOST=127.0.0.1 PGUSER=pasanaku PGPASSWORD=… PGDATABASE=pasanaku \
      python3 -I docs/trabajo/2026-12-05-marketplace-socios/evidencia/r0-arreglos-mutantes.py
Sale con 1 si algún mutante sobrevive o si la suite sin mutantes no da 0 FAIL.
"""

import pathlib
import re
import subprocess
import sys

AQUI = pathlib.Path(__file__).resolve().parent
SUITE = AQUI / "h1-invariantes.sql"


def psql(*args, entrada=None):
    return subprocess.run(["psql", "-X", "-q", "-At", *args], input=entrada, text=True,
                          capture_output=True, check=False)


def definicion(funcion):
    r = psql("-c", f"SELECT pg_get_functiondef('publicidad.{funcion}'::regproc)")
    if r.returncode != 0 or not r.stdout.strip():
        sys.exit(f"no pude leer publicidad.{funcion}: {r.stderr}")
    return r.stdout


def reemplazar(funcion, viejo, nuevo):
    texto = definicion(funcion)
    patron = re.compile(viejo, re.S)
    if not patron.search(texto):
        sys.exit(f"el mutante no aplica: {viejo!r} no está en {funcion}")
    return patron.sub(nuevo, texto, count=1) + ";"


ESTADOS = r"\('ENTREGA_CONFIRMADA', 'PAGADA'\)"
MUTANTES = {
    "M1 reseña sin chequeo de publicación": lambda: reemplazar(
        "fn_pub_resena_elegible", r"\s*OR v_publicacion IS DISTINCT FROM NEW\.publicacion_comercial_id", ""),
    "M2 reseña sin chequeo de socio": lambda: reemplazar(
        "fn_pub_resena_elegible", r"\s*OR v_socio IS DISTINCT FROM NEW\.socio_comercial_id", ""),
    "M3 reseña acepta RETENIDA": lambda: reemplazar(
        "fn_pub_resena_elegible", ESTADOS, "('ENTREGA_CONFIRMADA', 'PAGADA', 'RETENIDA')"),
    "M4 reseña acepta PAGO_FALLIDO y LIBERADA": lambda: reemplazar(
        "fn_pub_resena_elegible", ESTADOS, "('ENTREGA_CONFIRMADA', 'PAGADA', 'PAGO_FALLIDO', 'LIBERADA')"),
    "M5 sugerencia acepta PAGO_FALLIDO y LIBERADA": lambda: reemplazar(
        "fn_pub_sugerencia_elegible", ESTADOS, "('ENTREGA_CONFIRMADA', 'PAGADA', 'PAGO_FALLIDO', 'LIBERADA')"),
    "M6 reseña inmutable sin clave ni publicación": lambda: reemplazar(
        "fn_pub_resena_inmutable",
        r"\s*OR NEW\.publicacion_comercial_id IS DISTINCT FROM OLD\.publicacion_comercial_id(.*?)"
        r"\s*OR NEW\.clave_idempotencia IS DISTINCT FROM OLD\.clave_idempotencia", r"\1"),
    "M7 reseña sin chequeo de comprador": lambda: reemplazar(
        "fn_pub_resena_elegible", r"v_comprador IS DISTINCT FROM NEW\.escrita_por\s*OR ", ""),
    "M8 sugerencia sin trigger de inmutabilidad": lambda:
        "DROP TRIGGER tg_sugerencia_socio_inmutable ON publicidad.sugerencia_socio;",
    "M9 respuesta editable (sin la cláusula A8)": lambda: reemplazar(
        "fn_pub_resena_inmutable", r"\s*IF OLD\.respuesta_socio IS NOT NULL.*?END IF;", ""),
    "M10 CHECK de respuesta sin la clave": lambda: (
        "ALTER TABLE publicidad.resena_compra DROP CONSTRAINT ck_resena_compra_respuesta;"
        " ALTER TABLE publicidad.resena_compra ADD CONSTRAINT ck_resena_compra_respuesta CHECK ("
        " (respuesta_socio IS NULL AND respondida_por IS NULL AND respondida_en IS NULL)"
        " OR (respuesta_socio IS NOT NULL AND respondida_por IS NOT NULL AND respondida_en IS NOT NULL));"),
    "M11 clave de respuesta no única": lambda: "DROP INDEX publicidad.uq_resena_compra_clave_respuesta;",
    "M12 clave de denuncia no única": lambda: "DROP INDEX publicidad.uq_denuncia_resena_clave_idempotencia;",
}


def correr(mutante_sql):
    entrada = "\\set ON_ERROR_STOP on\nBEGIN;\n" + mutante_sql + "\n\\i " + str(SUITE) + "\n"
    r = psql("-v", "ON_ERROR_STOP=1", entrada=entrada)
    if r.returncode != 0:
        return None, r.stderr.strip().splitlines()[-1:]
    filas = [l for l in r.stdout.splitlines() if re.fullmatch(r"\d+\|\d+", l)]
    fallas = [l.split("|")[1] for l in r.stdout.splitlines() if l.count("|") == 3 and "|FAIL" in l]
    pas, fal = (int(x) for x in filas[-1].split("|"))
    return (pas, fal), fallas


def main():
    base, _ = correr("SELECT 1;")
    print(f"sin mutante: {base[0]} PASS | {base[1]} FAIL")
    ok = base is not None and base[1] == 0
    for nombre, generar in MUTANTES.items():
        res, fallas = correr(generar())
        if res is None:
            print(f"{nombre}: ERROR al correr ({fallas})")
            ok = False
            continue
        muere = res[1] > 0
        ok = ok and muere
        detalle = "; ".join(f[:70] for f in fallas[:3])
        print(f"{nombre}: {res[0]} PASS | {res[1]} FAIL → {'MUERE' if muere else 'SOBREVIVE'}"
              + (f"  [{detalle}]" if detalle else ""))
    print("RESULTADO:", "todos los mutantes mueren" if ok else "HAY MUTANTES VIVOS o la base falla")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
