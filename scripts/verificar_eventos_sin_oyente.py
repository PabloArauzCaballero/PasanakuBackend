#!/usr/bin/env python3
"""
Todo evento que se emite lo escucha alguien, o esta declarado por que no.

    python3 scripts/verificar_eventos_sin_oyente.py             (falla ante un evento o un oyente suelto sin declarar)
    python3 scripts/verificar_eventos_sin_oyente.py --lista     (ademas imprime los huecos con duena)
    python3 scripts/verificar_eventos_sin_oyente.py --bajar     (saca de la declaracion lo que ya se resolvio)
    python3 scripts/verificar_eventos_sin_oyente.py --self-test

Por que existe: `grupos.retiro_liquidado` anunciaba cuanto devolverle a quien se retira de un grupo y ningun servicio lo
escuchaba. Un evento sin oyente no falla en ningun lado: se publica, y no pasa nada.

La declaracion (`docs/auditoria-produccion/eventos-sin-oyente.json`) separa lo que no es lo mismo:

  informativos        evento -> motivo. Nadie tiene que actuar, y se dice por que.
  falta_oyente        evento -> {duena, que_falta}. Hueco CONOCIDO: alguien tiene que actuar o confirmarlo.
  sin_revisar         los que ya estaban al nacer este control. Solo puede bajar (`tope_sin_revisar`).
  oyentes_sin_emisor  evento -> {duena, que_falta}. Al reves: alguien escucha algo que nadie emite.

Un evento nuevo nace con su oyente, o entra en una de las dos primeras con su explicacion: nunca en `sin_revisar`.

Hay hechos que NUNCA se le avisan a la persona (`SIN_AVISO`): un oyente de `notificaciones` sobre uno de ellos falla.

Es estatico: dice que existe un `@KafkaListener` para ese topico, no que este encendido ni que haga lo correcto. Los
emitidos salen de `registrar_esquemas.py` y los oyentes de `listar_topicos.py`: no hay otro lector del codigo.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re
import sys

R = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(R / "scripts"))
import listar_topicos  # noqa: E402

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

DECLARACION = R / "docs" / "auditoria-produccion" / "eventos-sin-oyente.json"
PREFIJO = "aportaya."
ATRASADOS = ".atrasados"  # `ReenvioDeAtrasados.SUFIJO`: el mismo hecho, a un tema que solo lee quien lo asienta
# Decision de la orquestadora (2026-12-25): los hechos de Cumplimiento no se le avisan a la persona por ningun canal. Estan
# prohibidos todos, tambien los que se agreguen despues, salvo los que se aprobaron uno por uno.
SIN_AVISO = "cumplimiento."
SE_AVISAN = {"cumplimiento.reclamo_respondido", "cumplimiento.reclamo_prorrogado", "cumplimiento.instancia_resuelta",
             "cumplimiento.diligencia_observada"}
LISTAS = ("informativos", "falta_oyente", "sin_revisar", "oyentes_sin_emisor")


def reenviables(raiz: pathlib.Path = R) -> set[str]:
    """Lo que un servicio puede volver a mandar cuando Kafka ya no lo guarda (`ReenvioDeAtrasados`): lo dice su configuracion."""
    tipos: set[str] = set()
    for yml in raiz.glob("servicios/*/src/main/resources/application.yml"):
        m = re.search(r"^    atrasados:\n(?:\s*#.*\n)*\s+permitidos: >-\n((?:        \S.*\n)+)", yml.read_text(encoding="utf-8"), re.M)
        if m:
            tipos |= {t.strip() for t in m.group(1).split(",") if t.strip()}
    return tipos


def medir() -> tuple[set[str], set[str], set[str]]:
    """(emitidos, escuchados, escuchados por notificaciones), sin el prefijo del topico."""
    emitidos = {tipo for sitio in listar_topicos.registrar_esquemas.sitios()[0] for tipo, _ in sitio["tipos"]}
    emitidos |= {t for t in listar_topicos.tipos_de_evento() if t.endswith(".indicador_calculado")}
    emitidos |= {t + ATRASADOS for t in reenviables() if t in emitidos}
    escuchados: set[str] = set()
    por_notificaciones: set[str] = set()
    for o in listar_topicos.oyentes():
        if o["ilegibles"]:
            raise SystemExit(f"FALLA {o['archivo']}: no se que topico escucha: {', '.join(o['ilegibles'])}")
        suyos = {t.removeprefix(PREFIJO) for t in o["topicos"]}
        for patron in o["patrones"]:
            suyos |= {t for t in emitidos if re.fullmatch(patron, PREFIJO + t)}
        escuchados |= suyos
        if o["archivo"].startswith("servicios/notificaciones/"):
            por_notificaciones |= suyos
    return emitidos, escuchados, por_notificaciones


def prohibidos(por_notificaciones: set[str]) -> list[str]:
    return [f"`{e}` lo escucha notificaciones, y es un hecho que no se le avisa a la persona: saca ese oyente, o pedi que se apruebe y sumalo a SE_AVISAN."
            for e in sorted(por_notificaciones - SE_AVISAN) if e.startswith(SIN_AVISO)]


def comparar(emitidos: set[str], escuchados: set[str], d: dict) -> list[str]:
    mal = []
    donde: dict[str, str] = {}
    for lista in LISTAS:
        for e in d[lista]:
            if e in donde:
                mal.append(f"`{e}` esta declarado dos veces: en {donde[e]} y en {lista}.")
            donde[e] = lista
    sin_oyente = emitidos - escuchados
    for e in sorted(sin_oyente - set(donde)):
        mal.append(f"`{e}` se emite y nadie lo escucha. Agrega su @KafkaListener, o declaralo en {DECLARACION.name}:"
                   " en `informativos` con el motivo, o en `falta_oyente` con duena y que_falta.")
    for e in sorted((escuchados - emitidos) - set(donde)):
        mal.append(f"`{e}` tiene un @KafkaListener y nadie lo emite: ese aviso no llega nunca.")
    for e, motivo in d["informativos"].items():
        if not isinstance(motivo, str) or len(motivo.strip()) < 20:
            mal.append(f"`{e}` esta como informativo sin un motivo que lo explique.")
    for lista in ("falta_oyente", "oyentes_sin_emisor"):
        for e, v in d[lista].items():
            if not isinstance(v, dict) or not all(str(v.get(k, "")).strip() for k in ("duena", "que_falta")):
                mal.append(f"`{e}` en {lista} necesita `duena` y `que_falta`.")
    if len(d["sin_revisar"]) > d["tope_sin_revisar"]:
        mal.append(f"`sin_revisar` tiene {len(d['sin_revisar'])} y su tope es {d['tope_sin_revisar']}: esa lista solo baja.")
    return mal


def resueltos(emitidos: set[str], escuchados: set[str], d: dict) -> list[str]:
    """Lo declarado que ya no hace falta declarar."""
    sobran = [e for lista in LISTAS[:3] for e in d[lista] if e not in emitidos - escuchados]
    return sorted(sobran + [e for e in d["oyentes_sin_emisor"] if e not in escuchados - emitidos])


def bajar(d: dict, sobran: list[str]) -> dict:
    nuevo = dict(d)
    for lista in LISTAS:
        nuevo[lista] = ([e for e in d[lista] if e not in sobran] if isinstance(d[lista], list)
                        else {e: v for e, v in d[lista].items() if e not in sobran})
    nuevo["tope_sin_revisar"] = min(d["tope_sin_revisar"], len(nuevo["sin_revisar"]))
    return nuevo


def self_test() -> int:
    base = {"informativos": {"a.info": "Queda como registro propio del servicio a."},
            "falta_oyente": {"a.hueco": {"duena": "b", "que_falta": "b tiene que pagar"}},
            "sin_revisar": ["a.viejo"], "tope_sin_revisar": 1,
            "oyentes_sin_emisor": {"c.fantasma": {"duena": "c", "que_falta": "nadie lo emite"}}}
    emitidos, escuchados = {"a.info", "a.hueco", "a.viejo", "a.oido"}, {"a.oido", "c.fantasma"}

    def con(**cambios) -> list[str]:
        return comparar(emitidos, escuchados, {**base, **cambios})

    casos = [
        (con() == [], "correcto: con oyente o declarado, pasa"),
        (len(comparar(emitidos | {"a.nuevo"}, escuchados, base)) == 1, "invalido: un evento nuevo sin oyente falla"),
        (len(comparar(emitidos, escuchados | {"c.otro"}, base)) == 1, "invalido: un oyente de algo que nadie emite falla"),
        (len(comparar(emitidos | {"a.nuevo"}, escuchados, {**base, "sin_revisar": ["a.viejo", "a.nuevo"]})) == 1,
         "limite: esconder el nuevo en sin_revisar supera el tope"),
        (len(con(informativos={"a.info": "nada"})) == 1, "invalido: informativo sin motivo"),
        (len(con(falta_oyente={"a.hueco": {"duena": "", "que_falta": "x"}})) == 1, "invalido: hueco sin duena"),
        (len(con(sin_revisar=["a.info"])) == 2, "invalido: declarado dos veces, y el que quedo afuera"),
        (comparar(emitidos, escuchados | {"a.hueco"}, base) == [], "limite: resolver un hueco no rompe el CI de nadie"),
        (resueltos(emitidos, escuchados | {"a.viejo"}, base) == ["a.viejo"], "lo resuelto se avisa"),
        (len(prohibidos({"cumplimiento.nuevo", "cumplimiento.reclamo_respondido"})) == 1,
         "invalido: notificaciones escucha un hecho que no se avisa"),
        (bajar(base, ["a.viejo"])["tope_sin_revisar"] == 0, "bajar tambien baja el tope"),
    ]
    for ok, nombre in casos:
        print(("PASS " if ok else "FAIL ") + nombre)
    return 0 if all(ok for ok, _ in casos) else 1


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--lista", action="store_true")
    ap.add_argument("--bajar", action="store_true")
    ap.add_argument("--self-test", action="store_true")
    a = ap.parse_args()
    if a.self_test:
        return self_test()
    d = json.loads(DECLARACION.read_text(encoding="utf-8"))
    emitidos, escuchados, por_notificaciones = medir()
    sobran = resueltos(emitidos, escuchados, d)
    if a.bajar:
        d = bajar(d, sobran)
        DECLARACION.write_text(json.dumps(d, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
        sobran = []
    mal = comparar(emitidos, escuchados, d) + prohibidos(por_notificaciones)
    if not emitidos or not escuchados:
        mal.append(f"se encontraron {len(emitidos)} emisores y {len(escuchados)} oyentes: el recorrido no encontro el codigo")
    if a.lista:
        for lista in ("falta_oyente", "oyentes_sin_emisor"):
            for e, v in d[lista].items():
                print(f"{lista} | {e} | {v['duena']} | {v['que_falta']}")
    print(f"emitidos {len(emitidos)} · con oyente {len(emitidos & escuchados)} · informativos {len(d['informativos'])}"
          f" · falta oyente {len(d['falta_oyente'])} · sin revisar {len(d['sin_revisar'])} (tope {d['tope_sin_revisar']})"
          f" · oyentes sin emisor {len(d['oyentes_sin_emisor'])}")
    for e in sobran:
        print(f"AVISO `{e}` ya esta resuelto: sacalo con --bajar.")
    for m in mal:
        print("FALLA " + m)
    return 1 if mal else 0


if __name__ == "__main__":
    sys.exit(main())
