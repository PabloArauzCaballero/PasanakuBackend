#!/usr/bin/env python3
"""H5.S1.M1 — inventario de topicos de Kafka con productor, consumidores y dueno, citando archivo:linea.

    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H5.S1.M1-inventariar.py <lista-del-broker.txt>

La lista de topicos sale del BROKER (`kafka-topics --list` contra el compose real), no del codigo. El rastreo reutiliza
los parsers de `scripts/listar_topicos.py` y el extractor de `scripts/registrar_esquemas.py` (ambos solo lectura) y agrega
la linea de cada cita. El relevo publica en `"aportaya." + tipo` (`plataforma/comun-mensajeria/.../EnvelopeDeEvento.java`).
Dueno = el servicio cuyo codigo EMITE el tipo (el prefijo no siempre es el servicio: `cumplimiento` emite `plan.*`,
`riesgo.*` y `seguridad.*`); si no hay emision encontrada, el servicio del prefijo, marcado `(por prefijo)`.
Ademas de los topicos del broker, agrega como filas los tipos que el codigo emite y el broker NO tiene (`SIN TOPICO`), y
marca como `FANTASMA` los topicos que no son un tipo de evento (prefijo de `startsWith`, nombre de metrica).
Salida: markdown en stdout. No escribe nada.
"""
import pathlib
import re
import sys

R = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(R / "scripts"))
import listar_topicos as lt
import registrar_esquemas as re_esq

SUF = ".DLT"


def lineas(archivo: pathlib.Path):
    return archivo.read_text(encoding="utf-8", errors="replace").splitlines()


def fuentes(raiz: pathlib.Path):
    for a in sorted(raiz.rglob("*.java")):
        if "/src/main/" in a.as_posix():
            yield a


def citas_productor(tipo: str) -> list[str]:
    """Literales `"<tipo>"` en src/main de TODOS los servicios. `emite` si un `new EventoDominio(` esta cerca; `metrica`
    si la linea declara una constante de metrica (no es un evento); `literal` si es un enum o un helper que emite.
    Un `literal` solo cuenta en el servicio del prefijo (en otro servicio suele ser un consumidor que compara el tipo);
    un `emite` cuenta en cualquier servicio. `startsWith("<tipo>")` es un prefijo de filtro: se marca `prefijo`."""
    lit = f'"{tipo}"'
    propio = "servicios/" + tipo.split(".")[0].replace("_", "-") + "/"
    citas = []
    for a in fuentes(R / "servicios"):
        rel = a.relative_to(R).as_posix()
        ls = lineas(a)
        for i, l in enumerate(ls):
            if lit in l:
                ventana = "\n".join(ls[max(0, i - 3): i + 1])
                if re.search(r"\bMETRICA[A-Z0-9_]*\s*=", l):
                    marca = "metrica"
                elif "startsWith(" + lit in l:
                    marca = "prefijo"
                elif "new EventoDominio(" in ventana:
                    marca = "emite"
                elif rel.startswith(propio):
                    marca = "literal"
                else:
                    continue
                citas.append(f"`{rel}:{i + 1}` ({marca})")
    return citas


def dueno_de(tipo: str, citas: list[str]) -> str:
    for marca in ("(emite)", "(literal)"):
        for c in citas:
            if c.endswith(marca) and c.startswith("`servicios/"):
                return c.split("/")[1]
    return tipo.split(".")[0].replace("_", "-") + " (por prefijo)"


def oyentes_con_linea():
    res = []
    for o in lt.oyentes():
        a = R / o["archivo"]
        ls = lineas(a)
        nums = [i + 1 for i, l in enumerate(ls) if "@KafkaListener(" in l and not l.strip().startswith("//")]
        res.append({**o, "lineas": nums})
    return res


def consumidores_de(topico: str, oys) -> list[str]:
    out = []
    for o in oys:
        if topico in o["topicos"] or any(re.fullmatch(p, topico) for p in o["patrones"]):
            servicio = o["archivo"].split("/")[1]
            out.append(f"{servicio} `{o['archivo']}:{','.join(map(str, o['lineas']))}`")
    return out


def main() -> int:
    broker = [t.strip() for t in pathlib.Path(sys.argv[1]).read_text().splitlines() if t.strip()]
    aportaya = sorted(t for t in broker if t.startswith("aportaya."))
    internos = sorted(t for t in broker if not t.startswith("aportaya."))
    oys = oyentes_con_linea()
    tipos_publicados = lt.tipos_de_evento()
    esquemas, hallazgos = re_esq.extraer()
    emitidos = set(esquemas) | {k for k in hallazgos if not k.startswith("(")}
    sin_topico = sorted("aportaya." + t for t in emitidos if "aportaya." + t not in broker)
    print("| Topico | Dueno (productor) | Emision `archivo:linea` | Consumidores `archivo:linea` |")
    print("|---|---|---|---|")
    sin_cita, fantasmas = [], []
    for t in sorted(aportaya + sin_topico):
        base = t.removesuffix(SUF)
        tipo = base[len("aportaya."):]
        if t.endswith(SUF):
            cons = consumidores_de(base, oys)
            print(f"| `{t}` | plataforma (DLT de `{base}`; la escribe el `DefaultErrorHandler` del consumidor) | "
                  f"`plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/ConfiguracionMensajeria.java:87` | "
                  f"reproceso manual (`ReprocesoDeColaMuerta.java`) — consumidores del topico base: {len(cons)} |")
            continue
        if t == "aportaya.identidad.revocacion":
            emis = ["`plataforma/comun-web/src/main/java/bo/aportaya/plataforma/web/seguridad/RevocacionDeSesion.java:32` (TEMA, fuera del outbox, GU-15)"]
        elif tipo.endswith(".indicador_calculado"):
            emis = ["`plataforma/comun-mensajeria/src/main/java/bo/aportaya/plataforma/mensajeria/PublicadorDeIndicadores.java:74` (emite, tipo armado en ejecucion)"]
        else:
            emis = citas_productor(tipo)
        if not emis:
            sin_cita.append(t)
        dueno = dueno_de(tipo, emis) if emis and not emis[0].startswith("`plataforma/") else (
            tipo.split(".")[0].replace("_", "-") + (" (por prefijo)" if not emis else ""))
        if (not emis and not consumidores_de(t, oys)) or (emis and all(c.endswith(("(metrica)", "(prefijo)")) for c in emis)):
            fantasmas.append(t)
            dueno = "**FANTASMA** (no es un tipo de evento)"
        if t in sin_topico:
            dueno += " · **SIN TOPICO EN EL BROKER**"
        cons = consumidores_de(t, oys)
        if t == "aportaya.identidad.revocacion":
            cons = ["todos los servicios (`RevocacionDeSesion`, relectura al arrancar)"]
        print(f"| `{t}` | {dueno} | {'<br>'.join(emis[:3]) + (f' (+{len(emis) - 3})' if len(emis) > 3 else '') or '**sin cita**'} | "
              f"{'<br>'.join(cons) if cons else 'ninguno (sin consumidor en el codigo)'} |")
    print()
    print(f"Topicos internos del broker: {', '.join(f'`{t}`' for t in internos) or 'ninguno'}")
    print(f"TOTAL aportaya.*={len(aportaya)} · DLT={sum(t.endswith(SUF) for t in aportaya)} · "
          f"con consumidor={sum(1 for t in aportaya if not t.endswith(SUF) and consumidores_de(t, oys))} · "
          f"sin cita de productor={len(sin_cita)} · tipos en el codigo={len(tipos_publicados)} · "
          f"emitidos sin topico={len(sin_topico)} · fantasmas={len(fantasmas)}")
    for t in sin_cita:
        print(f"SIN_CITA {t}")
    for t in sin_topico:
        print(f"SIN_TOPICO {t}")
    for t in fantasmas:
        print(f"FANTASMA {t}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
