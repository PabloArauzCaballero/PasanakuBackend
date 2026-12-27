#!/usr/bin/env python3
"""
Lo que el ERP dice sobre pagos y cobros coincide con lo que el borde deja pasar.

    python3 scripts/verificar_dinero_del_erp.py
    python3 scripts/verificar_dinero_del_erp.py --self-test

Dos archivos deciden lo mismo y nadie los lee juntos en tiempo de ejecucion:

  * `despliegue/kong/rutas-solo-test.yml` corta, fuera de local y test, pagar una factura y registrar un cobro;
  * `aportaya.erp.dinero.habilitado` hace que la pantalla ofrezca o no esas acciones.

Si difieren, la pantalla ofrece un boton que responde 404, o esconde algo que si funciona. Se habilitan juntos.
"""
from __future__ import annotations

import pathlib
import sys

import yaml

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

RAIZ = pathlib.Path(__file__).resolve().parent.parent
RUTAS = RAIZ / "despliegue" / "kong" / "rutas-solo-test.yml"
RECURSOS = RAIZ / "servicios" / "erp" / "src" / "main" / "resources"
COMPOSE = RAIZ / "docker-compose.coolify.yml"
CAMINOS = {
    "/erp/facturas-de-proveedor/{facturaId}/pagos": "pagar una factura",
    "/erp/cuentas-por-cobrar/{cuentaId}/cobros": "registrar un cobro",
}
VARIABLE = "APORTAYA_ERP_DINERO_HABILITADO"


def valor(texto: str):
    nodo = yaml.safe_load(texto) or {}
    for clave in ("aportaya", "erp", "dinero", "habilitado"):
        nodo = nodo.get(clave) if isinstance(nodo, dict) else None
    return nodo


def problemas(rutas: str, comun: str, perfiles: dict[str, str], compose: str) -> list[str]:
    cortados = {r.get("camino") for r in (yaml.safe_load(rutas) or {}).get("rutas", []) if r.get("servicio") == "erp"}
    faltan = [c for c in CAMINOS if c not in cortados]
    salida = []
    if faltan and len(faltan) < len(CAMINOS):
        salida.append(f"el borde corta una sola de las dos: falta {CAMINOS[faltan[0]]}. Se habilitan juntas.")
    base = valor(comun)
    if not isinstance(base, bool):
        return salida + [f"application.yml: aportaya.erp.dinero.habilitado tiene que ser true o false, y es {base!r}"]
    for perfil in ("production", "staging", "local", "test"):
        propio = valor(perfiles.get(perfil, ""))
        dice = base if propio is None else propio
        debe = True if perfil in ("local", "test") else bool(faltan)
        if dice is not debe:
            salida.append(
                f"perfil {perfil}: el ERP dice {str(dice).lower()} y el borde {'deja pasar' if debe else 'corta'} pagos y cobros"
            )
    if VARIABLE in compose:
        salida.append(f"docker-compose.coolify.yml define {VARIABLE}: taparia el valor que este control compara")
    return salida


def self_test() -> int:
    def rutas(*caminos: str) -> str:
        return yaml.safe_dump({"rutas": [{"servicio": "erp", "camino": c} for c in caminos]})

    def app(v: object) -> str:
        return yaml.safe_dump({"aportaya": {"erp": {"dinero": {"habilitado": v}}}})

    si = {"local": app(True), "test": app(True)}
    uno, dos = CAMINOS
    casos = [
        ("cortado y apagado", problemas(rutas(uno, dos), app(False), si, ""), 0),
        ("abierto y encendido", problemas(rutas(), app(True), {}, ""), 0),
        ("cortado y encendido", problemas(rutas(uno, dos), app(True), {}, ""), 2),
        ("abierto y apagado", problemas(rutas(), app(False), si, ""), 2),
        ("una sola cortada", problemas(rutas(uno), app(True), {}, ""), 1),
        ("produccion pisa el valor comun", problemas(rutas(uno, dos), app(False), {**si, "production": app(True)}, ""), 1),
        ("local apagado", problemas(rutas(uno, dos), app(False), {"test": app(True)}, ""), 1),
        ("sin declarar", problemas(rutas(uno, dos), "{}", si, ""), 1),
        ("texto en vez de booleano", problemas(rutas(uno, dos), app("${X:false}"), si, ""), 1),
        ("variable en el compose", problemas(rutas(uno, dos), app(False), si, f"{VARIABLE}: x"), 1),
        ("otro servicio no cuenta", problemas(rutas(uno, dos).replace("erp\n", "otro\n"), app(False), si, ""), 2),
    ]
    malos = [f"{n}: esperaba {e}, dio {p}" for n, p, e in casos if len(p) != e]
    print("\n".join(malos) or f"self-test: {len(casos)} casos, 0 fallas")
    return 1 if malos else 0


def main() -> int:
    if "--self-test" in sys.argv[1:]:
        return self_test()
    perfiles = {}
    for perfil in ("production", "staging", "local", "test"):
        archivo = RECURSOS / f"application-{perfil}.yml"
        perfiles[perfil] = archivo.read_text(encoding="utf-8") if archivo.exists() else ""
    hallazgos = problemas(
        RUTAS.read_text(encoding="utf-8"),
        (RECURSOS / "application.yml").read_text(encoding="utf-8"),
        perfiles,
        COMPOSE.read_text(encoding="utf-8"),
    )
    for h in hallazgos:
        print(f"  FALLA · {h}")
    if not hallazgos:
        print("  OK    · el ERP y el borde dicen lo mismo sobre pagos y cobros")
    return 1 if hallazgos else 0


if __name__ == "__main__":
    raise SystemExit(main())
