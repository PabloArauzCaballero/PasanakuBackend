#!/usr/bin/env python3
"""Cada porcentaje sembrado declara su unidad y tiene piso y tope por concepto (condicion 147).

La base guarda dos unidades: FRACCION (0.13 es 13 %) y PORCENTAJE (2.00 es 2 %). La comision del turno se sembro 0.3 pensando
en 0,3 % donde el calculo lee una fraccion: cobraria 30 %. El piso tambien cuida: 0.02 donde se espera 2 cobra cien veces menos.

Una columna de porcentaje que no este declarada aca falla: quien la agrega escribe en que unidad la lee el codigo.
"""

from __future__ import annotations

import copy
import json
import re
import sys
from decimal import Decimal
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
MINIMOS = "infra/seeders/minimos"
FRACCION, PORCENTAJE = "FRACCION", "PORCENTAJE"
PARECE_PORCENTAJE = re.compile(
    r"porcent|alicuota|tasa|recargo|pct|factor_|quita|descuento"
)
# (tabla, columna) -> (unidad, {concepto: (piso, tope)}). "*" es cualquier otro concepto. El cero siempre vale: es gratis.
# Los topes son un freno a errores de carga, no una tarifa. El de mora es el legal (R-GRP-22).
DECLARADOS = {
    ("concepto_tarifa", "valor_porcentual"): (
        FRACCION,
        {"COM_ENTREGA": ("0.0005", "0.005")},
    ),
    ("regla_tarifa", "valor_porcentual"): (
        FRACCION,
        {"COM_ENTREGA": ("0.0005", "0.005")},
    ),
    ("impuesto", "alicuota"): (
        FRACCION,
        {"IVA": ("0.13", "0.13"), "IT": ("0.03", "0.03")},
    ),
    ("politica_mora", "valor_recargo"): (PORCENTAJE, {"PORCENTUAL": ("0.5", "3")}),
    ("proveedor_pago", "comision_porcentual"): (PORCENTAJE, {"*": ("0.1", "5")}),
    ("estrategia_cobranza", "quita_maxima_porcentaje"): (
        PORCENTAJE,
        {"*": ("1", "70")},
    ),
    ("proveedor_mensajeria", "salud_porcentaje"): (PORCENTAJE, {"*": ("1", "100")}),
    ("modelo_scoring", "factor_decaimiento_mensual"): (FRACCION, {"*": ("0.5", "1")}),
}
# Son importes, no porcentajes.
IMPORTES = {("politica_mora", "tope_recargo")}
# Error conocido, pendiente de la decision del usuario. Se corrige con una version NUEVA del tarifario; esta no se edita.
# Vale solo mientras ningun servicio cotice el hecho o cuando esa version deje de estar vigente.
CONOCIDOS = {
    ("concepto_tarifa", "COM_ENTREGA", "GENERAL", 1): {"0.3"},
    ("regla_tarifa", "COM_ENTREGA", "GENERAL", 1): {"0.35", "0.3", "0.25"},
}
HECHO_DEL_CONOCIDO = "ENTREGA_FONDO_ACREDITADA"


def concepto_de(tabla: str, fila: dict) -> str:
    if tabla == "regla_tarifa":
        return fila["concepto_tarifa_id"]["codigo"]
    if tabla == "politica_mora":
        return fila["tipo_recargo"]
    return str(fila.get("codigo") or fila.get("etapa") or "*")


def tarifario_de(tabla: str, fila: dict) -> tuple[str, int] | None:
    origen = fila.get("concepto_tarifa_id", {}) if tabla == "regla_tarifa" else fila
    t = origen.get("tarifario_id")
    return (t["codigo"], t["version"]) if isinstance(t, dict) else None


def revisar(
    semillas: dict[str, dict], hecho_en_uso: list[str]
) -> tuple[list[str], list[str], int]:
    """(fallas, avisos, comprobados)."""
    bloques = [
        (a, b)
        for a, d in semillas.items()
        for b in d.get("bloques", [])
        if "tabla" in b
    ]
    vigentes = {
        (f["codigo"], f["version"])
        for _, b in bloques
        if b["tabla"] == "tarifario"
        for f in b.get("filas", [])
        if f["estado"] == "VIGENTE"
    }
    fallas, avisos, comprobados = [], [], 0
    for archivo, b in bloques:
        tabla = b["tabla"]
        for fila in b.get("filas", []):
            for columna, valor in fila.items():
                if (
                    isinstance(valor, (bool, dict, list))
                    or valor is None
                    or not PARECE_PORCENTAJE.search(columna)
                ):
                    continue
                if (tabla, columna) in IMPORTES or columna.startswith("tipo_"):
                    continue
                donde = f"{archivo}: {tabla}.{columna}"
                try:
                    n = Decimal(str(valor))
                except ArithmeticError:
                    if (tabla, columna) in DECLARADOS:
                        fallas.append(
                            f"{donde} = «{valor}» no es un numero: con punto y sin %"
                        )
                    continue
                if (tabla, columna) not in DECLARADOS:
                    fallas.append(
                        f"{donde} no declara su unidad: agregala a DECLARADOS con lo que lee el codigo"
                    )
                    continue
                concepto = concepto_de(tabla, fila)
                if tabla == "politica_mora" and concepto == "FIJO":
                    continue  # con recargo fijo la columna es un importe
                comprobados += 1
                if n == 0:
                    continue
                unidad, rangos = DECLARADOS[(tabla, columna)]
                rango = rangos.get(concepto) or rangos.get("*")
                if rango is None:
                    fallas.append(
                        f"{donde} «{concepto}» = {n}: cobra y no tiene tope declarado"
                    )
                    continue
                piso, tope = map(Decimal, rango)
                if piso <= n <= tope:
                    continue
                en_porciento = (n * 100 if unidad == FRACCION else n).normalize()
                texto = f"{donde} «{concepto}» = {n} es {en_porciento:f} % ({unidad}); se admite de {piso} a {tope}"
                tarifario = tarifario_de(tabla, fila)
                if tarifario and str(n.normalize()) in CONOCIDOS.get(
                    (tabla, concepto, *tarifario), set()
                ):
                    if tarifario not in vigentes or not hecho_en_uso:
                        avisos.append(texto)
                        continue
                    texto += f". Y ahora se cobra: lo cotiza {', '.join(hecho_en_uso)}"
                fallas.append(texto)
    return fallas, avisos, comprobados


def quien_cotiza(raiz: Path, hecho: str) -> list[str]:
    return sorted(
        {
            f.relative_to(raiz).parts[1]
            for f in raiz.glob("servicios/*/src/main/java/**/*.java")
            if hecho in f.read_text(encoding="utf-8")
        }
    )


def leer(raiz: Path) -> dict[str, dict]:
    return {
        f.name: json.loads(f.read_text(encoding="utf-8"))
        for f in sorted((raiz / MINIMOS).glob("*.json"))
    }


def autoprueba() -> int:
    reales = leer(RAIZ)

    def con(tabla: str, columna: str, valor, donde=lambda f: True) -> dict[str, dict]:
        copia, tocadas = copy.deepcopy(reales), 0
        for d in copia.values():
            for b in d.get("bloques", []):
                for f in b.get("filas", []) if b.get("tabla") == tabla else []:
                    if donde(f):
                        f[columna] = valor
                        tocadas += 1
        assert tocadas, f"la autoprueba no encontro {tabla}.{columna}"
        return copia

    es = lambda codigo: lambda f: f.get("codigo") == codigo
    casos = [
        ("lo sembrado hoy pasa", reales, [], False),
        ("mora 200 falla", con("politica_mora", "valor_recargo", 200), [], True),
        (
            "mora 0.02 (fraccion) falla",
            con("politica_mora", "valor_recargo", 0.02),
            [],
            True,
        ),
        (
            "mora 3.01 pasa el tope legal",
            con("politica_mora", "valor_recargo", 3.01),
            [],
            True,
        ),
        ("mora 3 pasa", con("politica_mora", "valor_recargo", 3), [], False),
        ("IVA 13 falla", con("impuesto", "alicuota", 13, es("IVA")), [], True),
        (
            "recarga con porcentaje falla",
            con("concepto_tarifa", "valor_porcentual", 0.003, es("COM_RECARGA")),
            [],
            True,
        ),
        (
            "turno 0.003 pasa",
            con("concepto_tarifa", "valor_porcentual", 0.003, es("COM_ENTREGA")),
            [],
            False,
        ),
        (
            "turno 0.4 falla",
            con("concepto_tarifa", "valor_porcentual", 0.4, es("COM_ENTREGA")),
            [],
            True,
        ),
        ("turno conocido, si alguien lo cobra falla", reales, ["entregas"], True),
        (
            "turno conocido en version reemplazada pasa",
            con("tarifario", "estado", "REEMPLAZADO"),
            ["entregas"],
            False,
        ),
        (
            "con coma falla",
            con("politica_mora", "valor_recargo", "2,0"),
            [],
            True,
        ),
        (
            "con el signo falla",
            con("impuesto", "alicuota", "13%", es("IVA")),
            [],
            True,
        ),
        (
            "columna sin unidad falla",
            con("politica_mora", "tasa_nueva", 1.5),
            [],
            True,
        ),
    ]
    malos = 0
    for nombre, semillas, en_uso, debe_fallar in casos:
        bien = bool(revisar(semillas, en_uso)[0]) == debe_fallar
        malos += not bien
        print(f"  {'OK   ' if bien else 'FALLA'} {nombre}")
    return 1 if malos else 0


def main() -> int:
    if "--self-test" in sys.argv[1:]:
        return autoprueba()
    fallas, avisos, comprobados = revisar(
        leer(RAIZ), quien_cotiza(RAIZ, HECHO_DEL_CONOCIDO)
    )
    for a in avisos:
        print(f"  AVISO (conocido, hoy no se cobra): {a}")
    for f in fallas:
        print(f"  - {f}")
    if fallas:
        print(f"{len(fallas)} FALLAS en porcentajes sembrados.")
        return 1
    print(
        f"Cada porcentaje sembrado esta en su unidad y rango ({comprobados} comprobados)."
    )
    return 0


if __name__ == "__main__":
    sys.exit(main())
