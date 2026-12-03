#!/usr/bin/env python3
"""H5.S1.M1 — inventario de topicos de Kafka con productor, consumidores y dueno, citando archivo:linea.

    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H5.S1.M1-inventariar.py <lista-del-broker.txt>

La lista de topicos sale del BROKER (`kafka-topics --list` contra el compose real), no del codigo. El rastreo reutiliza
los parsers de `scripts/listar_topicos.py` (solo lectura) y agrega la linea de cada cita. Dueno = servicio cuyo esquema
es el prefijo del tipo (`aportaya.<esquema>.<hecho>`): el relevo publica en `"aportaya." + tipo` y el tipo es
`<esquema>.<hecho>` (`plataforma/comun-mensajeria/.../EnvelopeDeEvento.java`, `EventoDominio.tema()`).
Salida: markdown en stdout. No escribe nada.
"""
import pathlib
import re
import sys

R = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(R / "scripts"))
import listar_topicos as lt  # noqa: E402

SUF = ".DLT"


def lineas(archivo: pathlib.Path):
    return archivo.read_text(encoding="utf-8", errors="replace").splitlines()


def fuentes(raiz: pathlib.Path):
    for a in sorted(raiz.rglob("*.java")):
        if "/src/main/" in a.as_posix():
            yield a


def citas_productor(tipo: str) -> list[str]:
    """Literales `"<tipo>"` en src/main de servicios y plataforma; marca `emite` si un `new EventoDominio(` esta cerca."""
    esquema = tipo.split(".")[0]
    servicio = R / "servicios" / esquema.replace("_", "-")
    lit = f'"{tipo}"'
    citas = []
    for raiz in [servicio] if servicio.is_dir() else []:
        for a in fuentes(raiz):
            ls = lineas(a)
            for i, l in enumerate(ls):
                if lit in l:
                    ventana = "\n".join(ls[max(0, i - 3): i + 1])
                    marca = "emite" if "new EventoDominio(" in ventana else "literal"
                    citas.append(f"`{a.relative_to(R).as_posix()}:{i + 1}` ({marca})")
    return citas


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
    print("| Topico | Dueno (productor) | Emision `archivo:linea` | Consumidores `archivo:linea` |")
    print("|---|---|---|---|")
    sin_cita = []
    for t in aportaya:
        base = t[: -len(SUF)] if t.endswith(SUF) else t
        tipo = base[len("aportaya."):]
        dueno = tipo.split(".")[0].replace("_", "-")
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
        cons = consumidores_de(t, oys)
        if t == "aportaya.identidad.revocacion":
            cons = ["todos los servicios (`RevocacionDeSesion`, relectura al arrancar)"]
        print(f"| `{t}` | {dueno} | {'<br>'.join(emis[:3]) + (f' (+{len(emis) - 3})' if len(emis) > 3 else '') or '**sin cita**'} | "
              f"{'<br>'.join(cons) if cons else 'ninguno (sin consumidor en el codigo)'} |")
    print()
    print(f"Topicos internos del broker: {', '.join(f'`{t}`' for t in internos) or 'ninguno'}")
    print(f"TOTAL aportaya.*={len(aportaya)} · DLT={sum(t.endswith(SUF) for t in aportaya)} · "
          f"con consumidor={sum(1 for t in aportaya if not t.endswith(SUF) and consumidores_de(t, oys))} · "
          f"sin cita de productor={len(sin_cita)} · tipos en el codigo={len(tipos_publicados)}")
    for t in sin_cita:
        print(f"SIN_CITA {t}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
