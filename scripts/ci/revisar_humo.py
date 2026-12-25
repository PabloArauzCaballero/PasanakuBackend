#!/usr/bin/env python3
"""
El veredicto de la prueba de humo del esquema: lo que psql imprimio contra lo que el archivo declara.

    psql -f sql/50_verificacion/prueba_humo.sql > humo.txt 2> humo.err
    python3 scripts/ci/revisar_humo.py humo.txt humo.err
    python3 scripts/ci/revisar_humo.py --self-test

Buscar la palabra FALLA no alcanza: una consulta rota no imprime ni OK ni FALLA, y la comprobacion se pierde en verde. Da
rojo si hay una FALLA, un ERROR del motor que no sea el descuadre de R-BIL-01 —el unico caso que se rechaza al COMMIT y no
dentro de una funcion—, si alguna comprobacion declarada no respondio OK, o si el archivo no llego al final.
"""
from __future__ import annotations

import pathlib
import re
import sys

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

RAIZ = pathlib.Path(__file__).resolve().parents[2]
HUMO = RAIZ / "sql/50_verificacion/prueba_humo.sql"
TERMINO = "Prueba de humo terminada"
RE_ERROR = re.compile(r"\b(?:ERROR|FATAL|PANIC):\s*(.*)")
DESCUADRE = re.compile(r"R-BIL-01: transacci[oó]n \S+ descuadrada")

RE_FUNCION = re.compile(r"CREATE OR REPLACE FUNCTION pg_temp\..*?\$\$ LANGUAGE plpgsql;", re.S)
RE_COMENTARIO = re.compile(r"^\s*--.*$", re.M)
RE_CASO = re.compile(r"pg_temp\.debe_(fallar|pasar)\(\s*'((?:[^']|'')*)'")
RE_CASO_CUALQUIERA = re.compile(r"pg_temp\.debe_(?:fallar|pasar)\(")
RE_CONSULTA = re.compile(r"'OK    · ((?:[^']|'')+)'(?!\s*\|\|)")
# Un caso que depende de si la base esta sembrada: `CASE WHEN <hay catalogo> THEN debe_fallar(…) ELSE 'OK …' END`.
RE_ALTERNATIVA = re.compile(r"THEN\s+pg_temp\.debe_(fallar|pasar)\(\s*'((?:[^']|'')*)'(?:(?!;\s*$).)*?ELSE\s+'OK    · ((?:[^']|'')+)'", re.S | re.M)
RE_LISTA = re.compile(r"esperadas\(codigo, objeto\) AS \(VALUES(.*?)\n\)", re.S)
RE_PAR = re.compile(r"\(\s*'((?:[^']|'')*)'\s*,\s*'[^']*'\s*\)")


def linea(tipo: str, nombre: str) -> str:
    return "OK    · " + nombre.replace("''", "'") + (" → rechazado" if tipo == "fallar" else "")


def declaradas(sql: str) -> list[tuple[str, ...]]:
    """Las lineas OK que el archivo promete. Cada una es una tupla: mas de un texto solo si responde uno u otro."""
    cuerpo = RE_COMENTARIO.sub("", RE_FUNCION.sub("", sql))
    alternativas = [(linea(t, n), linea("", otra)) for t, n, otra in RE_ALTERNATIVA.findall(cuerpo)]
    cuerpo = RE_ALTERNATIVA.sub("", cuerpo)
    casos = RE_CASO.findall(cuerpo)
    if len(casos) != len(RE_CASO_CUALQUIERA.findall(cuerpo)):
        raise SystemExit("hay un debe_fallar/debe_pasar cuyo nombre no es un texto fijo: no se puede contar")
    unicas = [linea(tipo, n) for tipo, n in casos] + [linea("", n) for n in RE_CONSULTA.findall(cuerpo)]
    for lista in RE_LISTA.findall(cuerpo):
        unicas += [linea("", f"{par} presente") for par in RE_PAR.findall(lista)]
    return alternativas + [(u,) for u in unicas]


def revisar(sql: str, salida: str, errores: str) -> tuple[int, list[str]]:
    lineas = [l.strip() for l in salida.splitlines()]
    dijeron_ok = [l for l in lineas if l.startswith("OK")]
    males = [l for l in lineas if l.startswith("FALLA")]
    del_motor = [m[1] for m in RE_ERROR.finditer(errores)]
    males += [f"ERROR del motor: {e}" for e in del_motor if not DESCUADRE.match(e)]
    descuadres = sum(1 for e in del_motor if DESCUADRE.match(e))
    if descuadres != 1:
        males.append(f"el descuadre de R-BIL-01 se esperaba una vez y salio {descuadres}")
    faltan, sobran = declaradas(sql), []
    for ok in dijeron_ok:
        prometida = next((d for d in faltan if ok in d), None)
        faltan.remove(prometida) if prometida else sobran.append(ok)
    males += [f"no respondio: {' | '.join(f)}" for f in faltan] + [f"respondio y no esta declarada: {s}" for s in sobran]
    if TERMINO not in salida:
        males.append(f"no llego al final: falta «{TERMINO}»")
    return len(dijeron_ok), males


def informar(sql: str, salida: str, errores: str) -> int:
    ok, males = revisar(sql, salida, errores)
    print(f"prueba de humo: {ok} OK de {len(declaradas(sql))} declaradas · {len(males)} problemas")
    for m in males:
        print(f"  {m}")
    return 1 if males or not ok else 0


def self_test() -> int:
    sql = """CREATE OR REPLACE FUNCTION pg_temp.debe_fallar(p_caso TEXT) RETURNS TEXT AS $$
      BEGIN RETURN 'OK    · ' || p_caso; END $$ LANGUAGE plpgsql;
    SELECT pg_temp.debe_fallar('R-A sin dueño', $q$ x $q$);
    SELECT pg_temp.debe_pasar('alta', $q$ x $q$);
    -- SELECT pg_temp.debe_pasar('comentada', $q$ x $q$);
    SELECT CASE WHEN true THEN 'OK    · R-B cuadra' ELSE 'FALLA · R-B' END;
    WITH esperadas(codigo, objeto) AS (VALUES
      ('R-C tg_uno', 'tg_uno')
)
    SELECT 'OK    · ' || codigo || ' presente';
    SELECT CASE WHEN hay_catalogo
            THEN pg_temp.debe_fallar('R-D tope', $q$ x $q$)
            ELSE 'OK    · R-D sin catalogo' END;"""
    salida = ["OK    · R-A sin dueño → rechazado", "OK    · alta", "OK    · R-B cuadra",
              "OK    · R-C tg_uno presente", "OK    · R-D sin catalogo", TERMINO]
    descuadre = "psql:x:9: ERROR:  R-BIL-01: transacción 3-3 descuadrada (D=0.00, C=1.00)\n"
    unir = "\n".join
    casos = [
        ("todo bien", unir(salida), descuadre, True),
        ("con el catalogo sembrado responde la otra rama", unir(salida[:4] + ["OK    · R-D tope → rechazado", TERMINO]),
         descuadre, True),
        ("no respondio ninguna de las dos ramas", unir(salida[:4] + [TERMINO]), descuadre, False),
        ("una consulta rota no imprime nada", unir(salida[:2] + salida[3:]), descuadre, False),
        ("la consulta rota deja su error", unir(salida), descuadre + "psql:x:197: ERROR:  syntax error at end\n", False),
        ("una FALLA", unir(salida[:2] + ["FALLA · R-B"] + salida[3:]), descuadre, False),
        ("se corto antes del final", unir(salida[:-1]), descuadre, False),
        ("el descuadre no se rechazo", unir(salida), "", False),
        ("un OK repetido no tapa al que falta", unir([salida[0], salida[0]] + salida[2:]), descuadre, False),
        ("un NOTICE no es un error", unir(salida), descuadre + "NOTICE:  does not exist, skipping\n", True),
    ]
    mal = 0
    for nombre, s, e, bien in casos:
        paso = (revisar(sql, s, e)[1] == []) == bien
        mal += not paso
        print(f"{'ok  ' if paso else 'MAL '} {nombre}")
    print(f"{len(casos) - mal}/{len(casos)}")
    return 1 if mal else 0


def main() -> int:
    if sys.argv[1:] == ["--self-test"]:
        return self_test()
    if len(sys.argv) != 3:
        raise SystemExit("uso: revisar_humo.py <salida de psql> <errores de psql>")
    salida, errores = (pathlib.Path(a).read_text(encoding="utf-8") for a in sys.argv[1:])
    return informar(HUMO.read_text(encoding="utf-8"), salida, errores)


if __name__ == "__main__":
    raise SystemExit(main())
