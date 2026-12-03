#!/usr/bin/env python3
"""H5.S1.M1 — inventario de topicos de Kafka con productor, consumidores y dueno, citando archivo:linea.

    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H5.S1.M1-inventariar.py <lista-del-broker.txt>
    python3 .../H5.S1.M1-inventariar.py --verificar <inventario/kafka.md>

Fuentes (todas de solo lectura):
- la lista de topicos sale del BROKER (`kafka-topics --list` contra el compose real), no del codigo;
- los PRODUCTORES salen del rastreo de `scripts/registrar_esquemas.py` (`sitios()`): TODO `new EventoDominio(` de
  `servicios/*/src/main` resuelto a sus tipos (literal, constante, ternario, switch, variable local, parametro de un
  metodo emisor, enum), con 0 descartes. Ya no se buscan literales por prefijo de servicio: asi se perdian los tipos cuyo
  prefijo no es un servicio (`cumplimiento` emite `plan.*`, `riesgo.*`, `seguridad.*`; REV-G);
- los consumidores, de los `@KafkaListener` que lee `scripts/listar_topicos.py`.
Dos productores no pasan por `new EventoDominio(` en `servicios/`: `aportaya.identidad.revocacion` (`kafka.send` directo,
GU-15) y `<esquema>.indicador_calculado` (`PublicadorDeIndicadores`, tipo armado en ejecucion): se citan aparte.

Dueno = el servicio donde esta el sitio que EMITE (no el prefijo del tipo). Filas extra: los tipos emitidos que el broker
NO tiene (`SIN TOPICO EN EL BROKER`). Topicos del broker sin emision: consumidos -> G-1; no consumidos -> `FANTASMA`, con
el motivo que se ve en el codigo (constante de metrica, prefijo de `startsWith`).

`--verificar` cruza el rastreo contra la tabla del inventario y sale 1 si: falta la fila de un tipo emitido, la fila no
cita ningun sitio real de emision, ALGUNA de sus citas de emision (o su «literal en») no es un sitio que emite ese tipo
(REV-G2 ronda 2), una fila declara productor sin que haya emision, o un FANTASMA si se emite.
Salida: markdown en stdout. No escribe nada.
"""
import pathlib
import re
import sys

R = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(R / "scripts"))
import listar_topicos as lt  # noqa: E402
import registrar_esquemas as rx  # noqa: E402

SUF = ".DLT"
REVOCACION = "aportaya.identidad.revocacion"
CITA_REVOCACION = ("`servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/VigiaDeRevocaciones.java:177` "
                   "(`kafka.send(RevocacionDeSesion.TEMA, …)`, fuera del outbox, GU-15)")
CITA_INDICADOR = ("`plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/PublicadorDeIndicadores.java:74` "
                  "(emite `<modulo>.indicador_calculado`, tipo armado en ejecucion)")


def lineas(archivo: pathlib.Path):
    return archivo.read_text(encoding="utf-8", errors="replace").splitlines()


def emisiones() -> tuple[dict[str, list[dict]], list[dict]]:
    """{tipo: [{cita, via, origen, servicio}]} desde el rastreo de `registrar_esquemas.sitios()`, y los descartes."""
    resueltos, descartes, _ = rx.sitios()
    por_tipo: dict[str, list[dict]] = {}
    for s in resueltos:
        for tipo, origen in s["tipos"]:
            por_tipo.setdefault(tipo, []).append(
                {"cita": s["cita"], "via": s["via"], "origen": origen, "servicio": s["cita"].split("/")[1]})
    return por_tipo, descartes


def calculadores() -> set[str]:
    """Tipos `<esquema>.indicador_calculado` de los servicios que declaran un `CalculadorDeIndicadores`."""
    out = set()
    for servicio in sorted((R / "servicios").iterdir()):
        main = servicio / "src" / "main" / "java"
        if main.is_dir() and any("implements CalculadorDeIndicadores" in a.read_text(encoding="utf-8", errors="replace")
                                 for a in main.rglob("*.java")):
            out.add(servicio.name.replace("-", "_") + ".indicador_calculado")
    return out


def por_que_fantasma(tipo: str) -> str:
    """Lo que el codigo muestra de un literal que no es un tipo emitido (para explicar el FANTASMA)."""
    lit = f'"{tipo}"'
    for a in sorted((R / "servicios").glob("*/src/main/java/**/*.java")):
        for i, l in enumerate(lineas(a)):
            if lit in l:
                cita = f"`{a.relative_to(R).as_posix()}:{i + 1}`"
                if re.search(r"\bMETRICA[A-Z0-9_]*\s*=", l):
                    return f"nombre de metrica en {cita}"
                if "startsWith(" + lit in l:
                    return f"prefijo de `startsWith` en {cita}"
                return f"literal sin emision en {cita}"
    return "ningun literal en el codigo"


def oyentes_con_linea():
    res = []
    for o in lt.oyentes():
        ls = lineas(R / o["archivo"])
        nums = [i + 1 for i, l in enumerate(ls) if "@KafkaListener(" in l and not l.strip().startswith("//")]
        res.append({**o, "lineas": nums})
    return res


def consumidores_de(topico: str, oys) -> list[str]:
    out = []
    for o in oys:
        if topico in o["topicos"] or any(re.fullmatch(p, topico) for p in o["patrones"]):
            out.append(f"{o['archivo'].split('/')[1]} `{o['archivo']}:{','.join(map(str, o['lineas']))}`")
    return out


def _cita_emision(e: dict) -> str:
    extra = "" if e["via"] in ("literal", "constante") else f"; literal en `{e['origen']}`"
    return f"`{e['cita']}` ({e['via']}{extra})"


def generar(lista_broker: pathlib.Path) -> int:
    broker = {t.strip() for t in lista_broker.read_text().splitlines() if t.strip()}
    internos = sorted(t for t in broker if not t.startswith("aportaya."))
    emis, descartes = emisiones()
    indicadores = calculadores()
    oys = oyentes_con_linea()
    emitidos = set(emis) | indicadores | {REVOCACION[len("aportaya."):]}
    sin_topico = sorted("aportaya." + t for t in emitidos if "aportaya." + t not in broker)
    topicos = sorted({t for t in broker if t.startswith("aportaya.")} | set(sin_topico))
    print("| Topico | Dueno (productor) | Emision `archivo:linea` | Consumidores `archivo:linea` |")
    print("|---|---|---|---|")
    fantasmas, sin_productor = [], []
    for t in topicos:
        base = t.removesuffix(SUF)
        tipo = base[len("aportaya."):]
        if t.endswith(SUF):
            print(f"| `{t}` | plataforma (DLT de `{base}`; la escribe el `DefaultErrorHandler` del consumidor) | "
                  f"`plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/ConfiguracionMensajeria.java:87` | "
                  f"reproceso manual (`ReprocesoDeColaMuerta.java`) — consumidores del topico base: {len(consumidores_de(base, oys))} |")
            continue
        cons = consumidores_de(t, oys)
        if t == REVOCACION:
            dueno, cita = "identidad", CITA_REVOCACION
            cons = ["todos los servicios (`RevocacionDeSesion`, relectura al arrancar)"]
        elif tipo in emis:
            lista = emis[tipo]
            dueno = ", ".join(sorted({e["servicio"] for e in lista}))
            cita = "<br>".join(_cita_emision(e) for e in lista[:3]) + (f" (+{len(lista) - 3})" if len(lista) > 3 else "")
        elif tipo in indicadores:
            dueno, cita = tipo.split(".")[0].replace("_", "-"), CITA_INDICADOR
        elif cons:
            sin_productor.append(t)
            dueno, cita = "**SIN PRODUCTOR** (G-1)", "ninguna: se consume y nadie lo emite"
        else:
            fantasmas.append(t)
            dueno, cita = "**FANTASMA** (no es un tipo de evento; G-2)", por_que_fantasma(tipo)
        if t in sin_topico:
            dueno += " · **SIN TOPICO EN EL BROKER** (G-4)"
        print(f"| `{t}` | {dueno} | {cita} | {'<br>'.join(cons) if cons else 'ninguno (sin consumidor en el codigo)'} |")
    print()
    print(f"Topicos internos del broker: {', '.join(f'`{t}`' for t in internos) or 'ninguno'}")
    print(f"TOTAL broker aportaya.*={sum(t.startswith('aportaya.') for t in broker)} · DLT={sum(t.endswith(SUF) for t in broker)} · "
          f"tipos emitidos={len(emitidos)} (rastreo {len(emis)} + indicadores {len(indicadores)} + revocacion 1) · "
          f"emitidos sin topico={len(sin_topico)} · sin productor={len(sin_productor)} · fantasmas={len(fantasmas)} · "
          f"descartes del rastreo={len(descartes)} · filas={len(topicos)}")
    for t in sin_topico:
        print(f"SIN_TOPICO {t}")
    for t in sin_productor:
        print(f"SIN_PRODUCTOR {t}")
    for t in fantasmas:
        print(f"FANTASMA {t}")
    for d in descartes:
        print(f"DESCARTE {d['cita']}: {d['motivo']}")
    return 1 if descartes else 0


def _citas_ajenas(t: str, columna: str, lista: list[dict]) -> list[str]:
    """TODA cita de emision de la fila tiene que ser un sitio que emite ese tipo, y su «literal en» el origen de ese
    sitio para ese tipo (REV-G2 ronda 2: con `any` alcanzaba que UNA cita fuera real; 18 filas de `identidad` citaban
    ademas un sitio que no emite el tipo)."""
    reales = {e["cita"] for e in lista}
    origenes = {(e["cita"], e["origen"]) for e in lista}
    fallos = []
    for segmento in columna.split("<br>"):
        m = re.match(r"\s*`(servicios/[^`]+:\d+)`", segmento)
        if not m:
            continue
        cita = m.group(1)
        if cita not in reales:
            fallos.append(f"{t}: cita `{cita}` y ese sitio no emite el tipo (sitios reales: {', '.join(sorted(reales))})")
            continue
        literal = re.search(r"literal en `([^`]+)`", segmento)
        if literal and (cita, literal.group(1)) not in origenes:
            fallos.append(f"{t}: `{cita}` cita el literal en `{literal.group(1)}`, que no es el origen de ese tipo en ese sitio")
    return fallos


def verificar(inventario: pathlib.Path) -> int:
    filas = {}
    for l in inventario.read_text(encoding="utf-8").splitlines():
        m = re.match(r"^\| `(aportaya\.[^`]+)` \| ([^|]*) \| ([^|]*) \|", l)
        if m:
            filas[m.group(1)] = (m.group(2), m.group(3))
    emis, descartes = emisiones()
    indicadores = calculadores()
    fallos = []
    for tipo, lista in sorted(emis.items()):
        t = "aportaya." + tipo
        if t not in filas:
            fallos.append(f"FALTA la fila de {t} (emitido en {lista[0]['cita']})")
        elif "FANTASMA" in filas[t][0] or "SIN PRODUCTOR" in filas[t][0]:
            fallos.append(f"{t} se emite ({lista[0]['cita']}) pero la fila dice «{filas[t][0]}»")
        elif not any(e["cita"] in filas[t][1] for e in lista):
            fallos.append(f"{t}: la fila no cita ningun sitio real de emision ({lista[0]['cita']} …)")
        else:
            fallos += _citas_ajenas(t, filas[t][1], lista)
    for t, (dueno, _) in sorted(filas.items()):
        tipo = t[len("aportaya."):]
        if t.endswith(SUF) or t == REVOCACION or tipo in indicadores:
            continue
        if tipo not in emis and not ("FANTASMA" in dueno or "SIN PRODUCTOR" in dueno):
            fallos.append(f"{t} declara productor «{dueno}» y el rastreo no encuentra ninguna emision")
    for d in descartes:
        fallos.append(f"DESCARTE del rastreo {d['cita']}: {d['motivo']}")
    for f in fallos:
        print(f"FALLO {f}")
    print(f"verificar inventario: {len(emis)} tipos emitidos por `new EventoDominio(` · {len(filas)} filas · "
          f"faltantes={sum(f.startswith('FALTA') for f in fallos)} · fallos={len(fallos)}")
    return 1 if fallos else 0


if __name__ == "__main__":
    if len(sys.argv) == 3 and sys.argv[1] == "--verificar":
        raise SystemExit(verificar(pathlib.Path(sys.argv[2])))
    raise SystemExit(generar(pathlib.Path(sys.argv[1])))
