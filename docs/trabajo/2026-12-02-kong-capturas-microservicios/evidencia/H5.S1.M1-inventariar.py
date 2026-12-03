#!/usr/bin/env python3
"""H5.S1.M1 — inventario de topicos de Kafka con productor, consumidores y dueno, citando archivo:linea.

    python3 docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H5.S1.M1-inventariar.py <lista-del-broker.txt>
    python3 .../H5.S1.M1-inventariar.py --verificar <inventario/kafka.md> [<lista-del-broker.txt>]

Fuentes (todas de solo lectura):
- la lista de topicos sale del BROKER (`kafka-topics --list` contra el compose real), no del codigo; `--verificar` usa
  por defecto `evidencia/H5.S1.M1-kafka-topics-list.txt`;
- los PRODUCTORES salen del rastreo de `scripts/registrar_esquemas.py` (`sitios()`): TODO `new EventoDominio(` de
  `servicios/*/src/main` resuelto a sus tipos, con 0 descartes. «literal en» cita la linea donde ESTA el literal del
  tipo (REV-G3 O-2: antes 32 citas apuntaban al inicio de la llamada que lo pasa); si el literal no aparece en las 8
  lineas siguientes, se rotula «llamada en»;
- los CONSUMIDORES salen de cada `@KafkaListener` de `servicios/*/src/main` y `plataforma/*/src/main`, leido por este
  script (no por `scripts/listar_topicos.py`, fuera del lote): `topics` (uno o `{…}`) y `topicPattern`, cada uno como
  expresion Java resuelta — literales, constantes del archivo y constantes de otra clase (`"aportaya." +
  X.TIPO_DEL_EVENTO`), por import o por paquete. Un listener que no se puede resolver es DESCARTE (exit 1), nunca se
  omite. Cada fila cita SOLO los listeners que escuchan ese topico, uno por cita (REV-G3: 12 citas falsas en 6 filas por
  citar todos los listeners del archivo).
Dos productores no pasan por `new EventoDominio(` en `servicios/`: `aportaya.identidad.revocacion` (`kafka.send` directo,
GU-15; lo lee `LectorDeRevocaciones` de `comun-web`, sin `@KafkaListener`) y `<esquema>.indicador_calculado`
(`PublicadorDeIndicadores`, tipo armado en ejecucion): se LOCALIZAN en el codigo y se citan aparte.

Dueno = el servicio donde esta el sitio que EMITE (no el prefijo del tipo). Filas extra: los tipos emitidos que el broker
NO tiene (`SIN TOPICO EN EL BROKER`). Topicos del broker sin emision: consumidos -> G-1; no consumidos -> `FANTASMA`, con
el motivo que se ve en el codigo (constante de metrica, prefijo de `startsWith`). Topicos consumidos sin `.DLT` en el
broker -> `SIN_DLT` (G-5).

`--verificar` es un CONTRATO semantico, no un chequeo de formato (REV-G3 punto 3). Lee CADA fila de la tabla y TODA cita
`servicios/…:N` o `plataforma/…:N` de cada celda, con o sin backticks, con cualquier separador (`<br>`, `; `, …) y con
`Archivo.java:a,b,c` expandido, y sale 1 si:
- hay una fila repetida, o falta / sobra una fila respecto de broker + tipos emitidos;
- el dueno no es el servicio de los sitios que emiten (o `plataforma` en una `.DLT`);
- en la columna de emision, alguna cita no es un sitio que emite ESE tipo, falta un sitio real, su «literal en» no es la
  linea del literal de ese tipo para ese sitio, o la via declarada no es la del rastreo; las filas de
  `indicador_calculado`, `identidad.revocacion` y `.DLT` se verifican contra su sitio localizado en el codigo, y las
  FANTASMA contra una linea que contenga el literal;
- en la columna de consumidores, alguna cita no es un `@KafkaListener` que escuche ESE topico, falta uno que si lo
  escucha, o el servicio rotulado no es el del listener;
- un topico consumido no tiene `.DLT` en el broker y el inventario no lo declara en G-5;
- hay descartes en el rastreo de emision o de listeners.
Ronda 5 (REV-G4): (1) las filas se leen como las muestra GFM (encabezado + separadora; pipe inicial/final opcional,
sangria, topico con o sin backticks, en `<code>`, con escapes) y una fila de topico fuera de la tabla de topicos, una
linea con pipe y topico que no es fila de ninguna tabla, o una fila no reconocida de esa tabla es FALLO; (2) toda
ocurrencia de `servicios/` o `plataforma/` tiene que ser una cita `…/Archivo.java:N` (lista `N, M`) a un archivo real
y a una linea dentro del archivo; referencias archivo:linea sueltas y numeros colgados son FALLO; (3) la via se valida
en CADA aparicion de un sitio, y un sitio no aparece mas veces que sus origenes reales.
Salida: markdown en stdout (generar) o una linea FALLO por defecto (verificar). No escribe nada.
"""
import pathlib
import re
import sys

R = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(R / "scripts"))
import registrar_esquemas as rx  # noqa: E402

AQUI = pathlib.Path(__file__).resolve().parent
LISTA_BROKER = AQUI / "H5.S1.M1-kafka-topics-list.txt"
SUF = ".DLT"
REVOCACION = "aportaya.identidad.revocacion"
# Ronda 5 (REV-G4 puntos 1-3): TODA ocurrencia de `servicios/` o `plataforma/` en una celda es el comienzo de una cita;
# tiene que ser EXACTAMENTE `ruta/de/Archivo.java:N` (lista `N, M` con o sin espacios) a un archivo real del repo. Lo que
# empieza asi y no cumple (otra extension, `…`, espacios, caracteres raros, archivo inexistente) es FALLO, nunca se ignora.
INICIO_CITA = re.compile(r"(?:servicios|plataforma)/")
CITA = re.compile(r"((?:servicios|plataforma)(?:/[A-Za-z0-9_-]+)+\.java):(\d+(?:[ \t]*,[ \t]*\d+)*)(?![\w./:\\-])")
ETIQUETA_LITERAL = re.compile(r"(literal|llamada) en `?$")
# Referencias a archivo:linea que NO empiezan con servicios/ o plataforma/ (`…/X.java:57`, `application.yml:12`) y
# numeros colgados de una cita (`X.java:57`, 65 / `X.java:57 y 65`): no se pueden verificar -> FALLO.
REF_SUELTA = re.compile(r"[\w)\]`>]\.[A-Za-z]\w*\s*:\s*\d|\.java\b\s*:")
NUMERO_COLGADO = re.compile(r"\x00[^\w\x00]{0,6}(?:y|e|and|o)?[^\w\x00]{0,6}\d")


def lineas(archivo: pathlib.Path) -> list[str]:
    return archivo.read_text(encoding="utf-8", errors="replace").splitlines()


def _linea(cita: str) -> str:
    archivo, n = cita.rsplit(":", 1)
    if not (R / archivo).is_file():
        return ""
    ls = lineas(R / archivo)
    return ls[int(n) - 1] if 0 < int(n) <= len(ls) else ""


def _servicio(ruta: str) -> str:
    return ruta.split("/")[1]


def _java_main() -> list[pathlib.Path]:
    return sorted([*R.glob("servicios/*/src/main/java/**/*.java"), *R.glob("plataforma/*/src/main/java/**/*.java")])


# ---------------------------------------------------------------- emision

def _origen_exacto(origen: str, tipo: str) -> tuple[str, str]:
    """(«literal»|«llamada», cita): la linea donde esta `"tipo"`, buscando desde `origen` hasta 8 lineas abajo (el
    rastreo devuelve el inicio de la llamada que pasa el literal; REV-G3 O-2). Si no aparece: «llamada en» `origen`."""
    archivo, n = origen.rsplit(":", 1)
    ls = lineas(R / archivo)
    for k in range(int(n), min(int(n) + 9, len(ls) + 1)):
        if f'"{tipo}"' in ls[k - 1]:
            return "literal", f"{archivo}:{k}"
    return "llamada", origen


def emisiones() -> tuple[dict[str, list[dict]], list[dict]]:
    """{tipo: [{cita, via, origen, etiqueta, servicio}]} desde `registrar_esquemas.sitios()`, y los descartes."""
    resueltos, descartes, _ = rx.sitios()
    por_tipo: dict[str, list[dict]] = {}
    for s in resueltos:
        for tipo, origen in s["tipos"]:
            etiqueta, exacto = _origen_exacto(origen, tipo)
            por_tipo.setdefault(tipo, []).append({"cita": s["cita"], "via": s["via"], "origen": exacto,
                                                  "etiqueta": etiqueta, "servicio": _servicio(s["cita"])})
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


def _localizar(patron: str, raiz: str) -> list[str]:
    """Citas `archivo:linea` (fuera de comentarios) cuya linea casa `patron`."""
    out = []
    for a in sorted(R.glob(raiz)):
        texto = rx._blanquear_comentarios(a.read_text(encoding="utf-8", errors="replace"))
        for i, l in enumerate(texto.splitlines()):
            if re.search(patron, l):
                out.append(f"{a.relative_to(R).as_posix()}:{i + 1}")
    return out


def sitios_especiales() -> dict[str, list[str]]:
    """Los sitios que no son `new EventoDominio(` en `servicios/`, LOCALIZADOS en el codigo (no fijados a mano)."""
    return {
        "indicador": _localizar(r'new EventoDominio\(\s*\w+\s*\+\s*"\.indicador_calculado"',
                                "plataforma/comun-mensajeria/src/main/java/**/PublicadorDeIndicadores.java"),
        "revocacion": _localizar(r"\bkafka\.send\(\s*RevocacionDeSesion\.TEMA\b", "servicios/*/src/main/java/**/*.java"),
        "lector_revocacion": _localizar(r"\bpartitionsFor\(\s*RevocacionDeSesion\.TEMA\b",
                                        "plataforma/comun-web/src/main/java/**/*.java"),
        "dlt": _localizar(r"TopicPartition\(\s*registro\.topic\(\)\s*\+\s*SUFIJO_COLA_MUERTA",
                          "plataforma/comun-mensajeria/src/main/java/**/ConfiguracionMensajeria.java"),
    }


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


# ---------------------------------------------------------------- consumidores (@KafkaListener)

class _Resolutor:
    """Evalua expresiones Java de texto: `"a" + B + X.C`, con constantes del archivo o de otra clase."""

    def __init__(self):
        self.por_nombre: dict[str, list[pathlib.Path]] = {}
        for a in _java_main():
            self.por_nombre.setdefault(a.stem, []).append(a)
        self.textos: dict[pathlib.Path, str] = {}

    def texto(self, a: pathlib.Path) -> str:
        if a not in self.textos:
            self.textos[a] = rx._blanquear_comentarios(a.read_text(encoding="utf-8", errors="replace"))
        return self.textos[a]

    def clase(self, nombre: str, desde: pathlib.Path) -> pathlib.Path:
        candidatos = self.por_nombre.get(nombre, [])
        imp = re.search(rf"\bimport\s+([\w.]+)\.{re.escape(nombre)}\s*;", self.texto(desde))
        if imp:
            sufijo = imp.group(1).replace(".", "/") + f"/{nombre}.java"
            elegidos = [c for c in candidatos if c.as_posix().endswith(sufijo)]
        else:
            elegidos = [c for c in candidatos if c.parent == desde.parent]
        if len(elegidos) != 1:
            raise ValueError(f"clase `{nombre}` (desde {desde.name}): {len(elegidos)} candidatas")
        return elegidos[0]

    def constante(self, nombre: str, a: pathlib.Path, prof: int) -> str:
        texto = self.texto(a)
        m = re.search(rf"\bString\s+{re.escape(nombre)}\s*=(?!=)", texto)
        if not m:
            raise ValueError(f"constante `{nombre}` no declarada como String en {a.name}")
        resto = texto[m.end():]
        fin = rx._nivel_superior(resto, ";")
        if fin < 0:
            raise ValueError(f"constante `{nombre}` sin `;` en {a.name}")
        return self.evaluar(resto[:fin], a, prof + 1)

    def evaluar(self, expr: str, a: pathlib.Path, prof: int = 0) -> str:
        if prof > 5:
            raise ValueError(f"constantes encadenadas mas de 5 niveles en {a.name}")
        expr, partes = expr.strip(), []
        while True:
            corte = rx._nivel_superior(expr, "+")
            partes.append(expr if corte < 0 else expr[:corte])
            if corte < 0:
                break
            expr = expr[corte + 1:]
        valor = ""
        for p in (x.strip() for x in partes):
            if re.fullmatch(r'"(?:[^"\\]|\\.)*"', p):
                if "${" in p:
                    raise ValueError(f"placeholder de propiedad {p} (no se resuelve desde el codigo)")
                valor += p[1:-1].encode("utf-8").decode("unicode_escape")
            elif re.fullmatch(r"[A-Z_][A-Z0-9_]*", p):
                valor += self.constante(p, a, prof)
            elif re.fullmatch(r"[A-Z]\w*\.[A-Z_][A-Z0-9_]*", p):
                clase, nombre = p.split(".")
                valor += self.constante(nombre, self.clase(clase, a), prof)
            else:
                raise ValueError(f"expresion no resoluble `{p}` en {a.name}")
        return valor


def oyentes() -> tuple[list[dict], list[dict]]:
    """Cada `@KafkaListener(` de `servicios/*/src/main` y `plataforma/*/src/main` (fuera de comentarios):
    [{cita, servicio, topicos, patrones}] y los descartes [{cita, motivo}]."""
    res = _Resolutor()
    hallados, descartes = [], []
    for a in _java_main():
        texto = res.texto(a)
        for m in re.finditer(r"@KafkaListener\s*\(", texto):
            cita = f"{a.relative_to(R).as_posix()}:{texto.count(chr(10), 0, m.start()) + 1}"
            try:
                args, _ = rx._argumentos(texto, m.end() - 1)
                topicos, patrones = [], []
                for arg in args:
                    kv = re.fullmatch(r"(\w+)\s*=\s*(.+)", arg, re.S)
                    if not kv:
                        raise ValueError(f"argumento sin nombre `{arg[:40]}`")
                    clave, valor = kv.group(1), kv.group(2).strip()
                    if clave == "topics":
                        exprs = [valor]
                        if valor.startswith("{"):
                            cuerpo, exprs = valor[1:-1], []
                            while cuerpo.strip():
                                corte = rx._nivel_superior(cuerpo, ",")
                                exprs.append(cuerpo if corte < 0 else cuerpo[:corte])
                                cuerpo = "" if corte < 0 else cuerpo[corte + 1:]
                        topicos += [res.evaluar(e, a) for e in exprs if e.strip()]
                    elif clave == "topicPattern":
                        patrones.append(res.evaluar(valor, a))
                    elif clave == "topicPartitions":
                        raise ValueError("topicPartitions no soportado")
                if not topicos and not patrones:
                    raise ValueError("sin `topics` ni `topicPattern`")
                hallados.append({"cita": cita, "servicio": _servicio(cita), "topicos": topicos, "patrones": patrones})
            except ValueError as e:
                descartes.append({"cita": cita, "motivo": str(e)})
    return hallados, descartes


def escucha(o: dict, topico: str) -> bool:
    return topico in o["topicos"] or any(re.fullmatch(p, topico) for p in o["patrones"])


def consumidores_de(topico: str, oys: list[dict]) -> list[dict]:
    return [o for o in oys if escucha(o, topico)]


# ---------------------------------------------------------------- modelo esperado (una fuente para generar y verificar)

def modelo(broker: set[str]) -> dict:
    emis, descartes = emisiones()
    oys, descartes_oy = oyentes()
    esp = sitios_especiales()
    indicadores = calculadores()
    emitidos = set(emis) | indicadores | {REVOCACION[len("aportaya."):]}
    sin_topico = sorted("aportaya." + t for t in emitidos if "aportaya." + t not in broker)
    topicos = sorted({t for t in broker if t.startswith("aportaya.")} | set(sin_topico))
    consumidos = sorted({t for t in topicos if not t.endswith(SUF) and consumidores_de(t, oys)}
                        | {t for o in oys for t in o["topicos"]})
    vacios = [f"{k}: 0 sitios localizados" for k, v in esp.items() if not v]
    return {"emis": emis, "oys": oys, "esp": esp, "indicadores": indicadores, "emitidos": emitidos,
            "sin_topico": sin_topico, "topicos": topicos, "consumidos": consumidos,
            "sin_dlt": [t for t in consumidos if t + SUF not in broker],
            "descartes": descartes + [{"cita": d["cita"], "motivo": "listener: " + d["motivo"]} for d in descartes_oy]
            + [{"cita": "sitios especiales", "motivo": v} for v in vacios]}


def clase_de(t: str, m: dict) -> str:
    tipo = t[len("aportaya."):]
    if t.endswith(SUF):
        return "dlt"
    if t == REVOCACION:
        return "revocacion"
    if tipo in m["emis"]:
        return "emitido"
    if tipo in m["indicadores"]:
        return "indicador"
    return "sin_productor" if consumidores_de(t, m["oys"]) else "fantasma"


def dueno_esperado(t: str, m: dict) -> str:
    tipo = t[len("aportaya."):]
    c = clase_de(t, m)
    d = {"dlt": f"plataforma (DLT de `{t.removesuffix(SUF)}`; la escribe el `DefaultErrorHandler` del consumidor)",
         "revocacion": "identidad",
         "emitido": ", ".join(sorted({e["servicio"] for e in m["emis"].get(tipo, [])})),
         "indicador": tipo.split(".")[0].replace("_", "-"),
         "sin_productor": "**SIN PRODUCTOR** (G-1)",
         "fantasma": "**FANTASMA** (no es un tipo de evento; G-2)"}[c]
    return d + (" · **SIN TOPICO EN EL BROKER** (G-4)" if t in m["sin_topico"] else "")


def _cita_emision(e: dict) -> str:
    extra = "" if e["via"] in ("literal", "constante") else f"; {e['etiqueta']} en `{e['origen']}`"
    return f"`{e['cita']}` ({e['via']}{extra})"


def _cita_oyente(o: dict) -> str:
    return f"{o['servicio']} `{o['cita']}`"


def fila(t: str, m: dict) -> str:
    c, tipo = clase_de(t, m), t[len("aportaya."):]
    cons = consumidores_de(t, m["oys"])
    if c == "dlt":
        cita = "<br>".join(f"`{x}`" for x in m["esp"]["dlt"])
        consumo = (f"reproceso manual (`ReprocesoDeColaMuerta.java`) — consumidores del topico base: "
                   f"{len(consumidores_de(t.removesuffix(SUF), m['oys']))}")
        return f"| `{t}` | {dueno_esperado(t, m)} | {cita} | {consumo} |"
    if c == "revocacion":
        cita = "<br>".join(f"`{x}` (`kafka.send(RevocacionDeSesion.TEMA, …)`, fuera del outbox, GU-15)"
                           for x in m["esp"]["revocacion"])
        lista = ([f"todos los servicios con comun-web: comun-web `{x}` (`KafkaConsumer` propio, sin `@KafkaListener`)"
                  for x in m["esp"]["lector_revocacion"]] + [_cita_oyente(o) for o in cons])
    elif c == "emitido":
        cita = "<br>".join(_cita_emision(e) for e in m["emis"][tipo])
        lista = [_cita_oyente(o) for o in cons]
    elif c == "indicador":
        cita = "<br>".join(f"`{x}` (emite `<modulo>.indicador_calculado`, tipo armado en ejecucion)"
                           for x in m["esp"]["indicador"])
        lista = [_cita_oyente(o) for o in cons]
    elif c == "sin_productor":
        cita, lista = "ninguna: se consume y nadie lo emite", [_cita_oyente(o) for o in cons]
    else:
        cita, lista = por_que_fantasma(tipo), []
    return (f"| `{t}` | {dueno_esperado(t, m)} | {cita} | "
            f"{'<br>'.join(lista) if lista else 'ninguno (sin consumidor en el codigo)'} |")


def generar(lista_broker: pathlib.Path) -> int:
    broker = {t.strip() for t in lista_broker.read_text().splitlines() if t.strip()}
    m = modelo(broker)
    print("| Topico | Dueno (productor) | Emision `archivo:linea` | Consumidores `archivo:linea` |")
    print("|---|---|---|---|")
    for t in m["topicos"]:
        print(fila(t, m))
    clases = [clase_de(t, m) for t in m["topicos"]]
    print()
    internos = sorted(t for t in broker if not t.startswith("aportaya."))
    print(f"Topicos internos del broker: {', '.join(f'`{t}`' for t in internos) or 'ninguno'}")
    print(f"TOTAL broker aportaya.*={sum(t.startswith('aportaya.') for t in broker)} · DLT={sum(t.endswith(SUF) for t in broker)} · "
          f"tipos emitidos={len(m['emitidos'])} (rastreo {len(m['emis'])} + indicadores {len(m['indicadores'])} + revocacion 1) · "
          f"emitidos sin topico={len(m['sin_topico'])} · sin productor={clases.count('sin_productor')} · "
          f"fantasmas={clases.count('fantasma')} · listeners={len(m['oys'])} · topicos consumidos={len(m['consumidos'])} · "
          f"consumidos sin DLT={len(m['sin_dlt'])} · descartes={len(m['descartes'])} · filas={len(m['topicos'])}")
    for t in m["sin_topico"]:
        print(f"SIN_TOPICO {t}")
    for t, c in zip(m["topicos"], clases):
        if c in ("sin_productor", "fantasma"):
            print(f"{c.upper()} {t}")
    for t in m["sin_dlt"]:
        print(f"SIN_DLT {t}")
    for o in m["oys"]:
        print(f"LISTENER {o['cita']} topics={o['topicos']} patrones={o['patrones']}")
    for d in m["descartes"]:
        print(f"DESCARTE {d['cita']}: {d['motivo']}")
    return 1 if m["descartes"] else 0


# ---------------------------------------------------------------- verificar (contrato)

def _ocurrencias(celda: str) -> list[tuple[str, str, int, int]]:
    """Toda cita valida de la celda, en orden y expandida: [(«sitio»|«literal»|«llamada», `archivo:N`, inicio, fin)]."""
    out = []
    for mm in CITA.finditer(celda):
        antes = ETIQUETA_LITERAL.search(celda[:mm.start()])
        rol = antes.group(1) if antes else "sitio"
        out += [(rol, f"{mm.group(1)}:{n.strip()}", mm.start(), mm.end()) for n in mm.group(2).split(",")]
    return out


def _citas(celda: str) -> list[tuple[str, str]]:
    return [(rol, x) for rol, x, _, _ in _ocurrencias(celda)]


def _formato_de_citas(t: str, col: str, celda: str) -> list[str]:
    """Ronda 5: toda ocurrencia de `servicios/`/`plataforma/` es una cita `Archivo.java:N` a un archivo real; nada de
    referencias archivo:linea sueltas ni numeros colgados. Lo que no se puede leer como cita es FALLO."""
    fallos = []
    validas = list(CITA.finditer(celda))
    for mi in INICIO_CITA.finditer(celda):
        # una ocurrencia vale si ES el comienzo de una cita valida o esta DENTRO de una (`bo/aportaya/plataforma/…`)
        if any(v.start() < mi.start() < v.end() for v in validas):
            continue
        mm = next((v for v in validas if v.start() == mi.start()), None)
        if not mm:
            trozo = celda[mi.start():mi.start() + 90].split("`")[0].split("<")[0]
            fallos.append(f"{t}: {col}: «{trozo}» no es una cita `servicios|plataforma/…/Archivo.java:N` legible "
                          f"(extension, caracteres o separador no admitidos)")
            continue
        ruta = (R / mm.group(1)).resolve()
        if not ruta.is_file() or R.resolve() not in ruta.parents:
            fallos.append(f"{t}: {col}: `{mm.group(1)}` no es un archivo del repo")
            continue
        total = len(lineas(ruta))
        for n in mm.group(2).split(","):
            if not 0 < int(n) <= total:
                fallos.append(f"{t}: {col}: `{mm.group(1)}:{n.strip()}` fuera del archivo ({total} lineas)")
    resto = CITA.sub("\x00", celda)
    if REF_SUELTA.search(resto.replace("\x00", " ")):
        fallos.append(f"{t}: {col}: referencia archivo:linea que no es una cita `servicios|plataforma/…:N` "
                      f"(«{REF_SUELTA.search(resto.replace(chr(0), ' ')).group(0)}…»)")
    if NUMERO_COLGADO.search(resto):
        fallos.append(f"{t}: {col}: numero de linea colgado despues de una cita (lista con separador no admitido)")
    return fallos


TABLA_SEP = re.compile(r"^ {0,3}\|?\s*:?-+:?\s*(\|\s*:?-+:?\s*)*\|?\s*$")
TOPICO = re.compile(r"aportaya\.[A-Za-z0-9_.]+")
FENCE = re.compile(r"^ {0,3}(`{3,}|~{3,})")


def _celdas_gfm(linea: str) -> list[str]:
    """Celdas como las parte GFM: pipe inicial/final opcional, sangria libre, `\\|` no separa."""
    l = linea.strip()
    if l.startswith("|"):
        l = l[1:]
    if l.endswith("|") and not l.endswith("\\|"):
        l = l[:-1]
    celdas, actual, i = [], "", 0
    while i < len(l):
        if l[i] == "\\" and i + 1 < len(l) and l[i + 1] == "|":
            actual += "|"
            i += 2
            continue
        if l[i] == "|":
            celdas.append(actual.strip())
            actual = ""
        else:
            actual += l[i]
        i += 1
    celdas.append(actual.strip())
    return celdas


def _topico_de(celda: str) -> str | None:
    """Primera celda normalizada como la ve quien lee: sin backticks, HTML, enfasis ni escapes."""
    import html
    c = html.unescape(re.sub(r"<[^>]*>", "", celda))
    c = re.sub(r"\\([!-/:-@\[-`{-~])", r"\1", c).replace("`", "").strip().strip("*").strip()
    return c if TOPICO.fullmatch(c) else None


def _filas(texto: str) -> tuple[list[tuple[int, str, list[str]]], list[str]]:
    """Ronda 5 (REV-G4 punto 1): TODA linea que GFM muestra como fila de una tabla, no solo `| \`aportaya.`.
    Una tabla = linea de encabezado + linea separadora; sus filas siguen hasta una linea en blanco, un titulo, una
    cita `>` o una cerca de codigo (una linea sin pipes sigue siendo fila en GFM). En la tabla de topicos (encabezado
    «Topico») toda fila tiene que ser un topico `aportaya.*` con 4 celdas; un topico como primera celda en cualquier
    otra tabla, o una linea con pipe y `aportaya.` que no es fila de ninguna tabla, es FALLO."""
    ls = texto.splitlines()
    filas, fallos, usadas, en_cerca = [], [], set(), None
    i = 0
    while i < len(ls):
        l = ls[i]
        mf = FENCE.match(l)
        if mf:
            en_cerca = None if en_cerca and mf.group(1)[0] == en_cerca else (en_cerca or mf.group(1)[0])
            usadas.add(i)
            i += 1
            continue
        if en_cerca:
            usadas.add(i)
            i += 1
            continue
        if ("|" in l and i + 1 < len(ls) and TABLA_SEP.match(ls[i + 1]) and "|" in ls[i + 1] + l
                and len(_celdas_gfm(l)) == len(_celdas_gfm(ls[i + 1]))):
            encabezado = _celdas_gfm(l)
            de_topicos = encabezado[0].replace("`", "").strip().lower() in ("topico", "tópico")
            if _topico_de(encabezado[0]):
                fallos.append(f"linea {i + 1}: encabezado de tabla con un topico como primera celda")
            usadas.update((i, i + 1))
            j = i + 2
            while j < len(ls) and ls[j].strip() and not re.match(r"^ {0,3}(#|>|`{3,}|~{3,})", ls[j]):
                usadas.add(j)
                celdas = _celdas_gfm(ls[j])
                topico = _topico_de(celdas[0])
                if de_topicos:
                    if not topico:
                        fallos.append(f"linea {j + 1}: fila de la tabla de topicos no reconocida («{celdas[0][:60]}»)")
                    elif len(celdas) != 4:
                        fallos.append(f"linea {j + 1}: fila mal formada ({len(celdas)} celdas)")
                    else:
                        filas.append((j + 1, topico, celdas[1:]))
                elif topico:
                    fallos.append(f"linea {j + 1}: fila de topico {topico} fuera de la tabla de topicos")
                j += 1
            i = j
            continue
        i += 1
    for k, l in enumerate(ls):
        if k not in usadas and "|" in l and "aportaya." in l:
            fallos.append(f"linea {k + 1}: linea con pipe y topico que no es fila de ninguna tabla")
        if k not in usadas and re.search(r"<t[rd]\b", l, re.I) and "aportaya." in l:
            fallos.append(f"linea {k + 1}: fila HTML con topico")
    return filas, fallos


def _verificar_emision(t: str, celda: str, m: dict) -> list[str]:
    c, tipo = clase_de(t, m), t[len("aportaya."):]
    citas = _citas(celda)
    fallos = _formato_de_citas(t, "emision", celda)
    if c == "emitido":
        reales = {e["cita"]: e for e in m["emis"][tipo]}
        origenes = {(e["cita"], e["etiqueta"], e["origen"]) for e in m["emis"][tipo]}
        vistos_sitio, vistos_origen, ultimo = set(), set(), None
        # un sitio aparece una vez por cada origen real (p. ej. parametro con 2 literales); mas apariciones = cita de mas
        cupo = {x: sum(e["cita"] == x for e in m["emis"][tipo]) for x in reales}
        for rol, x, _, fin in _ocurrencias(celda):
            if rol == "sitio":
                ultimo = x
                if x in reales and sum(1 for r, y, _, _ in _ocurrencias(celda) if r == "sitio" and y == x) > cupo[x] \
                        and x not in vistos_sitio:
                    fallos.append(f"{t}: emision cita `{x}` mas veces que sus {cupo[x]} origen(es) reales")
                vistos_sitio.add(x)
                if x not in reales:
                    fallos.append(f"{t}: emision cita `{x}` y ese sitio no emite el tipo "
                                  f"(reales: {', '.join(sorted(reales))})")
                    continue
                # ronda 5 (REV-G4 punto 3): la via de ESTA aparicion (la que sigue a esta cita), no la de la primera
                via = re.match(r"`?\s*\((\w+)", celda[fin:])
                if not via or via.group(1) != reales[x]["via"]:
                    fallos.append(f"{t}: `{x}` declara via «{via.group(1) if via else '?'}» y el rastreo dice "
                                  f"«{reales[x]['via']}»")
            elif (ultimo, rol, x) in origenes:
                vistos_origen.add((ultimo, rol, x))
            else:
                fallos.append(f"{t}: «{rol} en `{x}`» no es la linea del literal de ese tipo para el sitio `{ultimo}`")
        for x in sorted(set(reales) - vistos_sitio):
            fallos.append(f"{t}: falta el sitio real de emision `{x}`")
        for e in m["emis"][tipo]:
            if e["via"] not in ("literal", "constante") and (e["cita"], e["etiqueta"], e["origen"]) not in vistos_origen:
                fallos.append(f"{t}: falta «{e['etiqueta']} en `{e['origen']}`» del sitio `{e['cita']}`")
    elif c == "fantasma":
        if not citas and "ningun literal" not in celda:
            fallos.append(f"{t}: FANTASMA sin cita del literal que lo origina")
        for rol, x in citas:
            if rol != "sitio" or f'"{tipo}"' not in _linea(x):
                fallos.append(f"{t}: FANTASMA cita `{x}` y esa linea no contiene el literal \"{tipo}\"")
    else:
        esperadas = {"dlt": m["esp"]["dlt"], "revocacion": m["esp"]["revocacion"],
                     "indicador": m["esp"]["indicador"], "sin_productor": []}[c]
        if sorted(x for _, x in citas) != sorted(esperadas):
            fallos.append(f"{t} ({c}): emision cita {sorted(x for _, x in citas)} y el sitio localizado en el codigo "
                          f"es {sorted(esperadas)}")
        if c == "sin_productor" and "ninguna" not in celda:
            fallos.append(f"{t}: SIN PRODUCTOR y la celda de emision no dice «ninguna»")
    return fallos


def _verificar_consumo(t: str, celda: str, m: dict) -> list[str]:
    c = clase_de(t, m)
    fallos = []
    if c == "dlt":
        n = re.search(r"consumidores del topico base: (\d+)", celda)
        real = len(consumidores_de(t.removesuffix(SUF), m["oys"]))
        if not n or int(n.group(1)) != real or _citas(celda) or INICIO_CITA.search(celda) or REF_SUELTA.search(celda):
            fallos.append(f"{t}: la celda de consumo de la DLT debe decir «consumidores del topico base: {real}» sin citas")
        return fallos
    fallos += _formato_de_citas(t, "consumo", celda)
    por_cita = {o["cita"]: o for o in m["oys"]}
    esperadas = {o["cita"] for o in consumidores_de(t, m["oys"])}
    extra = set(m["esp"]["lector_revocacion"]) if c == "revocacion" else set()
    vistas = set()
    for mm in CITA.finditer(celda):
        rotulo = re.search(r"([\w-]+) `?$", celda[:mm.start()])
        for n in mm.group(2).split(","):
            x = f"{mm.group(1)}:{n.strip()}"
            if x in vistas:
                fallos.append(f"{t}: consumidor `{x}` citado dos veces")
            vistas.add(x)
            if x in extra:
                continue
            o = por_cita.get(x)
            if not o:
                fallos.append(f"{t}: consumidor `{x}` no es un @KafkaListener")
            elif not escucha(o, t):
                fallos.append(f"{t}: consumidor `{x}` es un @KafkaListener de {o['topicos'] or o['patrones']}, "
                              f"no de este topico")
            elif not rotulo or rotulo.group(1) != o["servicio"]:
                fallos.append(f"{t}: consumidor `{x}` rotulado «{rotulo.group(1) if rotulo else '?'}» y es de "
                              f"{o['servicio']}")
    for x in sorted((esperadas | extra) - vistas):
        fallos.append(f"{t}: falta el consumidor `{x}` (escucha este topico)")
    if not (esperadas | extra) and "ninguno" not in celda:
        fallos.append(f"{t}: sin consumidores en el codigo y la celda no dice «ninguno»")
    return fallos


def verificar(inventario: pathlib.Path, lista_broker: pathlib.Path) -> int:
    texto = inventario.read_text(encoding="utf-8")
    broker = {t.strip() for t in lista_broker.read_text().splitlines() if t.strip()}
    m = modelo(broker)
    filas, fallos = _filas(texto)
    vistos: dict[str, int] = {}
    for n, t, _ in filas:
        if t in vistos:
            fallos.append(f"fila REPETIDA {t} (lineas {vistos[t]} y {n})")
        vistos.setdefault(t, n)
    for t in sorted(set(m["topicos"]) - set(vistos)):
        fallos.append(f"FALTA la fila de {t}")
    for t in sorted(set(vistos) - set(m["topicos"])):
        fallos.append(f"SOBRA la fila de {t} (ni en el broker ni emitido)")
    for n, t, (dueno, emision, consumo) in filas:
        if t not in m["topicos"]:
            continue
        if dueno != dueno_esperado(t, m):
            fallos.append(f"{t} (linea {n}): dueno «{dueno}» y el esperado es «{dueno_esperado(t, m)}»")
        fallos += [f"{f} (linea {n})" for f in _verificar_emision(t, emision, m)]
        fallos += [f"{f} (linea {n})" for f in _verificar_consumo(t, consumo, m)]
    for t in m["sin_dlt"]:
        if not re.search(rf"G-5[^\n]*`{re.escape(t)}`", texto):
            fallos.append(f"{t} se consume, no tiene {SUF} en el broker y el inventario no lo declara en G-5")
    for d in m["descartes"]:
        fallos.append(f"DESCARTE {d['cita']}: {d['motivo']}")
    for f in fallos:
        print(f"FALLO {f}")
    citas = sum(len(_citas(e)) + len(_citas(c)) for _, _, (_, e, c) in filas)
    print(f"verificar inventario: {len(m['emis'])} tipos por `new EventoDominio(` · {len(m['oys'])} listeners · "
          f"{len(filas)} filas · citas leidas={citas} · faltantes={sum(f.startswith('FALTA') for f in fallos)} · "
          f"fallos={len(fallos)}")
    return 1 if fallos else 0


if __name__ == "__main__":
    if len(sys.argv) in (3, 4) and sys.argv[1] == "--verificar":
        raise SystemExit(verificar(pathlib.Path(sys.argv[2]),
                                   pathlib.Path(sys.argv[3]) if len(sys.argv) == 4 else LISTA_BROKER))
    raise SystemExit(generar(pathlib.Path(sys.argv[1])))
