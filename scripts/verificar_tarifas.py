#!/usr/bin/env python3
"""Condicion 98: toda operacion que un servicio cotiza tiene su concepto activo en el tarifario sembrado.

Sin concepto la operacion se rechaza (AP-CU30-01). Antes se leia como gratis, y un hecho mal escrito regalaba la comision sin
que nadie se enterara. Lo gratuito tambien se siembra, con metodo GRATUITO.

Los hechos salen del codigo de cada servicio que llama a `/comisiones/cotizaciones`: las constantes que declara para cotizar y
las que envia en sus pactos con tarifas. Un servicio que cotiza y no declara ninguno tambien falla: no se puede comprobar.

El control previo al despliegue (despliegue/diagnosticos/tarifario_vigente_incompleto.sql) mira esas mismas operaciones en la base
del ambiente: su lista tiene que ser la del codigo.

Condicion 146: la pagina publica muestra el costo con el mismo tarifario con que se cobra. Si alguien cambia uno solo, falla.
"""

from __future__ import annotations

import json
import re
import sys
import tempfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
SEMILLA = Path("infra/seeders/minimos/04-tarifario.json")
RUTA = "/comisiones/cotizaciones"
# Donde cada servicio nombra lo que cotiza: la enumeracion de operaciones, la constante del cliente y la del pago al aliado.
DECLARACIONES = [
    re.compile(r'^\s+[A-Z_]+\("([A-Z_]+)", \d+, \d+, \d+\)[,;]', re.MULTILINE),
    re.compile(r'\bHECHO_GENERADOR\s*=\s*"([A-Z_]+)"'),
]
COSTO_DE = re.compile(r'\.costoDe\(\s*((?:\w+\.)?[A-Z_]+|"[A-Z_]+")\s*,')
CONSTANTE = re.compile(r'\bString ([A-Z_]+)\s*=\s*"([A-Z_]+)"')


def hechos_del_servicio(principal: Path) -> tuple[bool, dict[str, str]]:
    """(si cotiza, {hecho: archivo donde se nombra})."""
    textos = {
        f: f.read_text(encoding="utf-8") for f in sorted(principal.rglob("*.java"))
    }
    cotiza = any(f'"{RUTA}"' in t for t in textos.values())
    hechos: dict[str, str] = {}
    if not cotiza:
        return False, hechos
    constantes = {
        (f.stem, n): v for f, t in textos.items() for n, v in CONSTANTE.findall(t)
    }
    for f, t in textos.items():
        cotizadora = "otizador" in t or RUTA in t
        for patron in DECLARACIONES:
            for h in patron.findall(t) if cotizadora else []:
                hechos.setdefault(h, f.name)
        for nombre in COSTO_DE.findall(t):
            if nombre.startswith('"'):
                hechos.setdefault(nombre.strip('"'), f.name)
                continue
            clase, _, constante = nombre.rpartition(".")
            valor = constantes.get((clase or f.stem, constante))
            hechos.setdefault(valor or f"?{nombre}", f.name)
    return True, hechos


def conceptos_activos(semilla: dict) -> set[str]:
    """Los hechos activos con un concepto activo en el tarifario GENERAL vigente."""
    filas = lambda tabla: [
        f for b in semilla["bloques"] if b["tabla"] == tabla for f in b["filas"]
    ]
    vigentes = {
        (t["codigo"], t["version"])
        for t in filas("tarifario")
        if t["estado"] == "VIGENTE"
    }
    activos = {h["codigo"] for h in filas("catalogo_hecho_generador") if h["activo"]}
    return {
        c["hecho_generador_id"]["codigo"]
        for c in filas("concepto_tarifa")
        if c["activo"]
        and c["tarifario_id"]["codigo"] == "GENERAL"
        and (c["tarifario_id"]["codigo"], c["tarifario_id"]["version"]) in vigentes
    } & activos


# El tarifario por omision de quien cobra y el de la simulacion publica (que lo trae el codigo si el yml no lo dice).
QUE_COBRA = re.compile(
    r"^\s+codigo-tarifario:\s*(?:\$\{\w+:)?(\w+)\}?\s*$", re.MULTILINE
)
QUE_MUESTRA = re.compile(r"\$\{aportaya\.tarifas\.simulacion\.tarifario:(\w+)\}")


def distinto_tarifario(raiz: Path) -> list[str]:
    muestra = {
        m
        for f in raiz.glob("servicios/tarifas/src/main/java/**/*.java")
        for m in QUE_MUESTRA.findall(f.read_text(encoding="utf-8"))
    }
    if not muestra:
        return []
    fallas = []
    for yml in sorted(raiz.glob("servicios/*/src/main/resources/application.yml")):
        for cobra in QUE_COBRA.findall(yml.read_text(encoding="utf-8")):
            if {cobra} != muestra:
                fallas.append(
                    f"{yml.parts[-5]}: cobra con el tarifario {cobra} y la pagina publica muestra {', '.join(sorted(muestra))}"
                )
    return fallas


CONTROL_PREVIO = Path("despliegue/diagnosticos/tarifario_vigente_incompleto.sql")


def control_previo_desfasado(raiz: Path, cotizados: set[str]) -> list[str]:
    archivo = raiz / CONTROL_PREVIO
    if not archivo.exists():
        return []
    lista = re.search(r"ARRAY\[([^\]]*)\]", archivo.read_text(encoding="utf-8"))
    mirados = set(re.findall(r"'([A-Z_]+)'", lista.group(1))) if lista else set()
    return [
        f"{CONTROL_PREVIO.name}: {'le falta' if h in cotizados else 'le sobra'} «{h}»"
        for h in sorted(cotizados ^ mirados)
    ]


def revisar(raiz: Path) -> tuple[list[str], int]:
    con_tarifa = conceptos_activos(
        json.loads((raiz / SEMILLA).read_text(encoding="utf-8"))
    )
    fallas: list[str] = distinto_tarifario(raiz)
    comprobados = 0
    cotizados: set[str] = set()
    for principal in sorted(raiz.glob("servicios/*/src/main/java")):
        servicio = principal.parts[-4]
        if servicio == "tarifas":
            continue
        cotiza, hechos = hechos_del_servicio(principal)
        if cotiza and not hechos:
            fallas.append(
                f"{servicio}: cotiza en tarifas y no se encontro que operaciones: declaralas como HECHO_GENERADOR"
            )
        cotizados |= set(hechos)
        for hecho, archivo in sorted(hechos.items()):
            comprobados += 1
            if hecho not in con_tarifa:
                fallas.append(
                    f"{servicio}: «{hecho}» ({archivo}) no tiene un concepto activo en {SEMILLA}"
                )
    for pacto in sorted((raiz / "contratos/pactos").glob("*-tarifas-*.json")):
        for hecho in sorted(
            set(
                re.findall(
                    r'"hechoGenerador":\s*"([A-Z_]+)"',
                    pacto.read_text(encoding="utf-8"),
                )
            )
        ):
            comprobados += 1
            if hecho not in con_tarifa:
                fallas.append(
                    f"{pacto.name}: «{hecho}» no tiene un concepto activo en {SEMILLA}"
                )
    return fallas + control_previo_desfasado(raiz, cotizados), comprobados


def con_control_previo(lista: str, cotizados: set[str]) -> list[str]:
    """Para la autoprueba: un control previo con esa lista."""
    with tempfile.TemporaryDirectory() as d:
        archivo = Path(d) / CONTROL_PREVIO
        archivo.parent.mkdir(parents=True)
        archivo.write_text(f"unnest(ARRAY[{lista}])", encoding="utf-8")
        return control_previo_desfasado(Path(d), cotizados)


def autoprueba() -> int:
    concepto = lambda h, activo=True: {
        "tarifario_id": {"codigo": "GENERAL", "version": 1},
        "hecho_generador_id": {"codigo": h},
        "activo": activo,
    }

    def caso(java: str, conceptos: list[dict]) -> list[str]:
        with tempfile.TemporaryDirectory() as d:
            raiz = Path(d)
            (raiz / SEMILLA).parent.mkdir(parents=True)
            (raiz / "contratos/pactos").mkdir(parents=True)
            (raiz / "servicios/uno/src/main/java").mkdir(parents=True)
            (raiz / "servicios/uno/src/main/java/Cotizador.java").write_text(
                java, encoding="utf-8"
            )
            hechos = [{"codigo": h, "activo": True} for h in ("A_HECHO", "B_HECHO")]
            tarifario = [{"codigo": "GENERAL", "version": 1, "estado": "VIGENTE"}]
            tablas = {
                "catalogo_hecho_generador": hechos,
                "tarifario": tarifario,
                "concepto_tarifa": conceptos,
            }
            (raiz / SEMILLA).write_text(
                json.dumps(
                    {"bloques": [{"tabla": t, "filas": f} for t, f in tablas.items()]}
                ),
                encoding="utf-8",
            )
            return revisar(raiz)[0]

    def con_tarifarios(cobra: str, muestra: str) -> list[str]:
        with tempfile.TemporaryDirectory() as d:
            raiz = Path(d)
            yml = raiz / "servicios/uno/src/main/resources/application.yml"
            java = raiz / "servicios/tarifas/src/main/java/Simular.java"
            for f, texto in (
                (yml, f"aportaya:\n  tarifas:\n    codigo-tarifario: {cobra}\n"),
                (java, f'"${{aportaya.tarifas.simulacion.tarifario:{muestra}}}"'),
            ):
                f.parent.mkdir(parents=True)
                f.write_text(texto, encoding="utf-8")
            return distinto_tarifario(raiz)

    llama = f'uri("{RUTA}"); '
    casos = [
        ("control previo al dia", con_control_previo("'A', 'B'", {"A", "B"}), 0),
        ("al control previo le falta una", con_control_previo("'A'", {"A", "B"}), 1),
        ("al control previo le sobra una", con_control_previo("'A', 'C'", {"A"}), 1),
        ("se muestra lo que se cobra", con_tarifarios("${COD:GENERAL}", "GENERAL"), 0),
        ("se muestra otro tarifario", con_tarifarios("GENERAL", "VIEJO"), 1),
        (
            "con su concepto pasa",
            caso(llama + 'String HECHO_GENERADOR = "A_HECHO";', [concepto("A_HECHO")]),
            0,
        ),
        (
            "sin concepto falla",
            caso(llama + 'String HECHO_GENERADOR = "B_HECHO";', [concepto("A_HECHO")]),
            1,
        ),
        (
            "concepto apagado falla",
            caso(
                llama + 'String HECHO_GENERADOR = "A_HECHO";',
                [concepto("A_HECHO", False)],
            ),
            1,
        ),
        (
            "hecho mal escrito falla",
            caso(llama + 'String HECHO_GENERADOR = "A_ECHO";', [concepto("A_HECHO")]),
            1,
        ),
        (
            "constante usada en costoDe",
            caso(
                llama + 'String ORIGEN = "B_HECHO"; x.costoDe(ORIGEN, 1);',
                [concepto("A_HECHO")],
            ),
            1,
        ),
        (
            "constante que no se resuelve",
            caso(llama + "x.costoDe(Otra.ORIGEN, 1);", [concepto("A_HECHO")]),
            1,
        ),
        ("cotiza y no dice que", caso(llama, [concepto("A_HECHO")]), 1),
        (
            "quien no cotiza no cuenta",
            caso('String HECHO_GENERADOR = "B_HECHO";', []),
            0,
        ),
    ]
    malos = [n for n, fallas, esperado in casos if len(fallas) != esperado]
    for n, fallas, esperado in casos:
        print(f"  {'OK   ' if len(fallas) == esperado else 'FALLA'} {n}")
    return 1 if malos else 0


def main() -> int:
    if "--self-test" in sys.argv[1:]:
        return autoprueba()
    fallas, comprobados = revisar(RAIZ)
    for f in fallas:
        print(f"  - {f}")
    if fallas:
        print(
            f"{len(fallas)} FALLAS: una operacion sin tarifa se rechaza. Si es gratuita, sembrala con metodo GRATUITO."
        )
        return 1
    print(f"Cada operacion que se cotiza tiene su tarifa ({comprobados} comprobadas).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
