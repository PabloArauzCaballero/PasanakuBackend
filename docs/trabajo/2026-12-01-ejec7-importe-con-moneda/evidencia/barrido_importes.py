#!/usr/bin/env python3
"""Barrido de SOLO LECTURA: importes sin moneda en contratos OpenAPI (regla 91.1.2).

    python3 barrido_importes.py <contrato.yaml> [...]

Un campo es IMPORTE si:
  - es `string` con un `pattern` de dos decimales (`\\.\\d{2}`), o
  - es `number`/`integer`/`string` y su nombre es de dinero (monto, total*, saldo*, importe,
    costo, neto, precio, comision, deuda, recaudado, aporte, cuota, bolsa, cobertura, multa,
    recargo, descuento, deduccion, tope, limite*Monto ...), excluyendo conteos y porcentajes.
Esta SIN MONEDA si no es un `$ref` (los `$ref` a Dinero/Importe/... se aceptan si el esquema
referido tiene `moneda`) y el objeto que lo contiene no tiene ninguna propiedad `moneda*`.

Imprime `archivo:linea  Esquema.campo  (tipo)` por hallazgo. Heuristico: la lista se revisa
a mano antes de repartirla. No modifica nada.
"""
from __future__ import annotations

import re
import sys
from pathlib import Path

import yaml

DINERO = re.compile(
    r"^(monto|importe|saldo|total|costo|neto|precio|comision|deuda|recaudado|conciliado|aporte|cuota|"
    r"bolsa|cobertura|multa|recargo|descuento|deduccion|tope|bruto|solicitado|retenido|disponible|"
    r"emitido|perdida|recuperacion|valor|tarifa|cargo|penalidad|interes|capital|garantia|faltante|"
    r"excedente|pagado|pendiente|adeudado|mora)",
    re.IGNORECASE,
)
NO_DINERO = re.compile(
    r"(cantidad|porcentaje|ratio|tasa|dias|numero|conteo|orden|id$|Id$|en$|En$|hasta$|desde$|fecha|"
    r"veces|plazo|meses|periodos|cupos|turnos|personas|puntos|score|nivel|version|estado|tipo|motivo|"
    r"descripcion|codigo|nombre|referencia|moneda|url|hash|clave|token|minimo$Cupos)",
)
DOS_DECIMALES = re.compile(r"\\\.\\d\{")


def nodo_a_py(n):
    return yaml.safe_load(yaml.serialize(n))


def mapa(n):
    return {k.value: v for k, v in n.value} if isinstance(n, yaml.MappingNode) else {}


def escalar(n, clave):
    v = mapa(n).get(clave)
    return v.value if isinstance(v, yaml.ScalarNode) else None


def tipos(n):
    v = mapa(n).get("type")
    if isinstance(v, yaml.ScalarNode):
        return {v.value}
    if isinstance(v, yaml.SequenceNode):
        return {x.value for x in v.value if isinstance(x, yaml.ScalarNode)}
    return set()


def ref_con_moneda(ref, esquemas):
    nombre = ref.rsplit("/", 1)[-1]
    destino = esquemas.get(nombre)
    if destino is None:
        return False
    props = mapa(mapa(destino).get("properties"))
    if any(k.lower().startswith("moneda") for k in props):
        return True
    for clave in ("allOf", "oneOf", "anyOf"):
        lista = mapa(destino).get(clave)
        if isinstance(lista, yaml.SequenceNode):
            for x in lista.value:
                r = escalar(x, "$ref")
                if r and ref_con_moneda(r, esquemas):
                    return True
    return False


def es_importe(nombre, prop, esquemas):
    m = mapa(prop)
    ref = escalar(prop, "$ref")
    for clave in ("allOf", "oneOf", "anyOf"):
        lista = m.get(clave)
        if isinstance(lista, yaml.SequenceNode):
            for x in lista.value:
                ref = ref or escalar(x, "$ref")
    if ref:
        return None  # un $ref se juzga por su destino, que se recorre aparte
    t = tipos(prop)
    patron = escalar(prop, "pattern") or ""
    if "string" in t and DOS_DECIMALES.search(patron):
        return "string decimal"
    if t & {"number", "integer", "string"} and DINERO.match(nombre) and not NO_DINERO.search(nombre):
        if "string" in t and escalar(prop, "format") in ("decimal", "number", "double"):
            return "string " + escalar(prop, "format")
        if "string" in t and (escalar(prop, "format") or mapa(prop).get("enum")):
            return None
        if "string" in t and not patron:
            return None  # cadena libre con nombre de dinero: no se asume importe
        return "/".join(sorted(t))
    return None


def recorrer(nodo, ruta, esquemas, hallazgos, archivo):
    if isinstance(nodo, yaml.MappingNode):
        m = mapa(nodo)
        props = m.get("properties")
        if isinstance(props, yaml.MappingNode):
            pm = mapa(props)
            tiene_moneda = any(k.lower().startswith("moneda") for k in pm)
            for k, v in pm.items():
                tipo = es_importe(k, v, esquemas)
                if tipo and not tiene_moneda:
                    hallazgos.append((archivo, v.start_mark.line + 1, f"{ruta}.{k}", tipo))
        for k, v in m.items():
            recorrer(v, f"{ruta}.{k}" if ruta else k, esquemas, hallazgos, archivo)
    elif isinstance(nodo, yaml.SequenceNode):
        for i, v in enumerate(nodo.value):
            recorrer(v, f"{ruta}[{i}]", esquemas, hallazgos, archivo)


def main(argv):
    total = 0
    for a in argv:
        raiz = yaml.compose(Path(a).read_text(encoding="utf-8"))
        esquemas = mapa(mapa(mapa(raiz).get("components")).get("schemas"))
        hallazgos = []
        recorrer(raiz, "", esquemas, hallazgos, a)
        for archivo, linea, campo, tipo in hallazgos:
            corto = campo.replace("components.schemas.", "").replace(".properties", "")
            print(f"{archivo}:{linea}\t{corto}\t({tipo})")
        print(f"# {a}: {len(hallazgos)} importe(s) sin moneda")
        total += len(hallazgos)
    print(f"# TOTAL: {total}")


if __name__ == "__main__":
    main(sys.argv[1:])
