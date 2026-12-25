#!/usr/bin/env python3
"""D8 (Pablo, 2026-12-08) · los GRANT de cada servicio los genera `scripts/generar_ddl.py`, no una mano.

    python3 -I scripts/test_generar_permisos.py

Cierra `ejec6-rls-otros-servicios` H3.M2. Falla (exit 1) si:
  * `sql/00_base/03_permisos.sql` no contiene, linea por linea, lo que emite `_grants_de_borrado()` (alguien lo
    edito a mano o no regenero tras tocar BORRABLES / NO_BORRABLES);
  * una tabla que nunca se borra (NO_BORRABLES: incluye `rol_permiso`, D3) o es append-only recibe un
    `GRANT DELETE`, o no recibe su `REVOKE DELETE` explicito (las NO_BORRABLES);
  * una tabla de BORRABLES no recibe su `GRANT DELETE` al rol de su esquema;
  * `puntaje_reputacion` / `componente_score` de transparencia quedan con DELETE.
"""
import pathlib
import sys

R = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(R / "scripts"))
import generar_ddl as g  # noqa: E402

# El mapa tabla -> esquema se arma igual que en generar(), sin emitir nada.
_mods, _registro, _ = g.cargar()
g.TABLA_ESQUEMA.clear()
for _k, _d in _mods.items():
    for _alias in _d["orden"]:
        _t = _d["entidades"][_alias]["tabla"]
        g.TABLA_ESQUEMA[_t] = g.esquema_de(_t, _k)

PERMISOS = (R / "sql/00_base/03_permisos.sql").read_text(encoding="utf-8")
fallos: list[str] = []


def exige(condicion: bool, mensaje: str) -> None:
    if not condicion:
        fallos.append(mensaje)


# 1. Lo emitido por el generador esta en el archivo aplicado.
for linea in g._grants_de_borrado():
    if linea.startswith(("GRANT", "REVOKE")):
        exige(linea in PERMISOS, f"falta en 03_permisos.sql: {linea}")

# 1b. SOLO_LECTURA (ADR-095): el servicio dueno no escribe el catalogo que lo controla.
for linea in g._revocaciones_de_escritura():
    if linea.startswith("REVOKE"):
        exige(linea in PERMISOS, f"falta en 03_permisos.sql: {linea}")
exige("par_incompatible" in g.SOLO_LECTURA, "par_incompatible deberia estar en SOLO_LECTURA")

# 2. NO_BORRABLES y APPEND_ONLY nunca reciben GRANT DELETE; las NO_BORRABLES llevan su REVOKE explicito.
for tabla in sorted(g.NO_BORRABLES):
    esquema = g.TABLA_ESQUEMA[tabla]
    exige(f"GRANT DELETE ON {esquema}.{tabla} " not in PERMISOS, f"GRANT DELETE sobre NO_BORRABLE {tabla}")
    exige(f"REVOKE DELETE ON {esquema}.{tabla} FROM {g.rol_de(esquema)};" in PERMISOS, f"falta REVOKE de {tabla}")
for tabla in sorted(g.APPEND_ONLY):
    esquema = g.TABLA_ESQUEMA.get(tabla)
    if esquema:
        exige(f"GRANT DELETE ON {esquema}.{tabla} " not in PERMISOS, f"GRANT DELETE sobre append-only {tabla}")

# 3. BORRABLES recibe su GRANT, al rol de SU esquema.
for tabla, (esquema, _quien, _motivo) in sorted(g.BORRABLES.items()):
    exige(f"GRANT DELETE ON {esquema}.{tabla} TO {g.rol_de(esquema)};" in PERMISOS, f"falta GRANT de {tabla}")

# 4. D3 + R9-01: estas cuatro NO se borran.
for tabla in ("rol_permiso", "puntaje_reputacion", "factor_mfa", "beneficiario_final"):
    exige(tabla in g.NO_BORRABLES, f"{tabla} deberia estar en NO_BORRABLES")
exige("componente_score" in g.APPEND_ONLY or "componente_score" in g.NO_BORRABLES,
      "componente_score deberia ser append-only o NO_BORRABLE")

if fallos:
    print("FALLOS:\n  " + "\n  ".join(fallos))
    sys.exit(1)
print(f"OK · {len(g.BORRABLES)} BORRABLES, {len(g.NO_BORRABLES)} NO_BORRABLES, {len(g.APPEND_ONLY)} APPEND_ONLY verificadas")
