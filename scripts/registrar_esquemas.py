#!/usr/bin/env python3
"""
Esquemas de los eventos de dominio en el Schema Registry (H5.S1.M2, lote G, ADR-060).

    python3 scripts/registrar_esquemas.py extraer [--verificar]   # codigo -> contratos/esquemas-eventos/*.json
    python3 scripts/registrar_esquemas.py registrar --registry http://schema-registry:8081

`extraer` lee el codigo (nunca inventa): por cada `new EventoDominio("<tipo>", <agregado>, <id>, Map.of(...), <corr>)`
de `servicios/*/src/main/java` con tipo LITERAL y carga `Map.of(...)` LITERAL, arma un JSON Schema (draft-07):

- `properties` y `required` = las claves del `Map.of`. `Map.of` rechaza valores nulos
  (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Map.html#unmodifiable), asi que toda clave
  esta siempre presente: por eso son obligatorias.
- el tipo del evento puede ser un literal o una constante `static final String X = "..."` del mismo archivo.
- tipo del valor, solo cuando el codigo lo dice sin ambiguedad: `x.toString()`, `String.valueOf(x)`, `x.name()`,
  literales de texto y constantes `static final String` del mismo archivo -> `string`; `true`/`false` -> `boolean`. Cualquier otra expresion queda SIN restriccion de tipo
  (`{}`): adivinar el tipo de una variable por su nombre es inventar.
- `additionalProperties: false`: la carga es un `Map.of` cerrado, no lleva otras claves.

Si un tipo se emite desde varios lugares con claves distintas, o su carga no es un `Map.of` literal (se arma en una
variable, en un metodo o con tipo calculado), NO se escribe esquema: se lista como hallazgo `SIN_PAYLOAD_ESTABLE`.

`--verificar` no escribe: compara lo extraido con lo que hay en disco y sale 1 si difieren (deriva codigo <-> esquemas)
o si algun sitio `new EventoDominio(` no termino ni en esquema ni en hallazgo (descarte mudo).

`registrar` sube cada archivo al subject `aportaya.<tipo>-value` (TopicNameStrategy, el default del serializador
de Confluent), fija la compatibilidad del subject en BACKWARD con `PUT /config/<subject>` y registra con
`POST /subjects/<subject>/versions` y `schemaType: JSON`. Idempotente: registrar el mismo esquema devuelve el mismo id.
API: https://github.com/confluentinc/schema-registry/blob/v7.7.1/core/src/main/java/io/confluent/kafka/schemaregistry/rest/resources/SubjectVersionsResource.java
y .../rest/resources/ConfigResource.java (tag v7.7.1 = la imagen confluentinc/cp-schema-registry:7.7.1).
Sin dependencias fuera de la biblioteca estandar.
"""
import argparse
import json
import pathlib
import re
import sys
import urllib.error
import urllib.request

R = pathlib.Path(__file__).resolve().parent.parent
SERVICIOS = R / "servicios"
DESTINO = R / "contratos" / "esquemas-eventos"
TIPO = re.compile(r"^[a-z_]+\.[a-z_]+$")
CT = "application/vnd.schemaregistry.v1+json"


def _argumentos(texto: str, inicio: int) -> tuple[list[str], int]:
    """Parte `( a, b(c, d), "e,f" )` desde el `(` en `inicio` en sus argumentos de primer nivel."""
    prof, actual, args, i, en_texto = 0, [], [], inicio, False
    while i < len(texto):
        c = texto[i]
        if en_texto:
            actual.append(c)
            if c == "\\":
                actual.append(texto[i + 1])
                i += 1
            elif c == '"':
                en_texto = False
        elif texto.startswith("//", i):
            # Un comentario de linea dentro de la llamada (con comas o parentesis) no es parte de ningun argumento.
            fin = texto.find("\n", i)
            i = len(texto) if fin < 0 else fin
            continue
        elif texto.startswith("/*", i):
            fin = texto.find("*/", i + 2)
            if fin < 0:
                raise ValueError("comentario sin cerrar")
            i = fin + 2
            continue
        elif c == "'":
            # Literal de caracter ('(' o ',' no abren ni separan nada).
            fin = i + 3 if texto[i + 1] == "\\" else i + 2
            actual.append(texto[i: fin + 1])
            i = fin + 1
            continue
        elif c == '"':
            en_texto = True
            actual.append(c)
        elif c in "([{":
            prof += 1
            if prof > 1:
                actual.append(c)
        elif c in ")]}":
            prof -= 1
            if prof == 0:
                args.append("".join(actual).strip())
                return args, i
            actual.append(c)
        elif c == "," and prof == 1:
            args.append("".join(actual).strip())
            actual = []
        else:
            actual.append(c)
        i += 1
    raise ValueError("parentesis sin cerrar")


_CONSTANTE = re.compile(r'\bstatic\s+final\s+String\s+([A-Z][A-Z0-9_]*)\s*=\s*"((?:[^"\\]|\\.)*)"\s*;')


def _tipo_de(expr: str, constantes: dict[str, str]) -> dict:
    e = re.sub(r"\s+", " ", expr).strip()
    if e in constantes or re.fullmatch(r'"(?:[^"\\]|\\.)*"', e):
        return {"type": "string"}
    if e in ("true", "false"):
        return {"type": "boolean"}
    if e.endswith((".toString()", ".name()")) or e.startswith("String.valueOf("):
        return {"type": "string"}
    return {}


def extraer() -> tuple[dict[str, dict], dict[str, str]]:
    sitios: dict[str, list[tuple[str, dict]]] = {}
    hallazgos: dict[str, str] = {}
    todos: list[str] = []  # cada `new EventoDominio(` visto: al final, todos tienen que estar cubiertos
    for archivo in sorted(SERVICIOS.glob("*/src/main/java/**/*.java")):
        texto = archivo.read_text(encoding="utf-8", errors="replace")
        # `static final String X = "..."` del MISMO archivo: un tipo o un valor en constante sigue siendo literal.
        constantes = dict(_CONSTANTE.findall(texto))
        for m in re.finditer(r"new EventoDominio\s*\(", texto):
            linea = texto.count("\n", 0, m.start()) + 1
            cita = f"{archivo.relative_to(R).as_posix()}:{linea}"
            todos.append(cita)
            # Ningun descarte es mudo: todo sitio que no da esquema queda como hallazgo con su cita.
            try:
                args, _ = _argumentos(texto, m.end() - 1)
            except ValueError as e:
                hallazgos[f"(no parseable) {cita}"] = str(e)
                continue
            if len(args) != 5:
                hallazgos[f"(no parseable) {cita}"] = f"{len(args)} argumentos en vez de 5"
                continue
            tipo_lit = re.fullmatch(r'"([^"]+)"', args[0])
            if tipo_lit:
                tipo = tipo_lit.group(1)
            elif args[0] in constantes:
                tipo = constantes[args[0]]
            else:
                hallazgos.setdefault(f"(tipo calculado) {cita}", "tipo no literal")
                continue
            if not TIPO.match(tipo):
                hallazgos[f"(tipo invalido) {cita}"] = f"«{tipo}» no es <modulo>.<evento>"
                continue
            carga = args[3]
            if not carga.startswith("Map.of("):
                hallazgos[tipo] = f"carga no literal ({carga[:40]}) en {cita}"
                sitios.setdefault(tipo, []).append((cita, None))
                continue
            try:
                pares, _ = _argumentos(carga, carga.index("("))
            except ValueError as e:
                hallazgos[tipo] = f"Map.of no parseable ({e}) en {cita}"
                sitios.setdefault(tipo, []).append((cita, None))
                continue
            pares = [p for p in pares if p]
            if len(pares) % 2:
                hallazgos[tipo] = f"Map.of impar en {cita}"
                sitios.setdefault(tipo, []).append((cita, None))
                continue
            props = {}
            for k, v in zip(pares[0::2], pares[1::2]):
                clave = re.fullmatch(r'"([^"]+)"', k)
                if not clave:
                    props = None
                    break
                props[clave.group(1)] = _tipo_de(v, constantes)
            if props is None:
                hallazgos[tipo] = f"clave no literal en {cita}"
            sitios.setdefault(tipo, []).append((cita, props))
    esquemas: dict[str, dict] = {}
    for tipo, lista in sorted(sitios.items()):
        if any(p is None for _, p in lista):
            hallazgos.setdefault(tipo, "carga no literal en algun sitio")
            continue
        claves = {tuple(sorted(p)) for _, p in lista}
        if len(claves) > 1:
            hallazgos[tipo] = "claves distintas segun el sitio: " + "; ".join(c for c, _ in lista)
            continue
        props: dict[str, dict] = {}
        for _, p in lista:
            for k, v in p.items():
                if k in props and props[k] != v:
                    props[k] = {}  # dos sitios no coinciden en el tipo: no se restringe
                else:
                    props.setdefault(k, v)
        esquemas[tipo] = {
            "$schema": "http://json-schema.org/draft-07/schema#",
            "title": tipo,
            # Sin numero de linea: moverse una linea no es un cambio de contrato ni merece una version nueva.
            "description": "Carga de aportaya." + tipo + ". Extraido de: "
            + ", ".join(sorted({c.rsplit(":", 1)[0] for c, _ in lista})),
            "type": "object",
            "properties": dict(sorted(props.items())),
            "required": sorted(props),
            "additionalProperties": False,
        }
    for tipo in esquemas:
        hallazgos.pop(tipo, None)
    # Contabilidad: un sitio que no termino ni en un esquema ni en un hallazgo es un descarte mudo, y eso no se admite.
    cubiertos = {c for t, lista in sitios.items() for c, _ in lista} | {
        k.split(") ", 1)[1] for k in hallazgos if k.startswith("(")}
    for cita in todos:
        if cita not in cubiertos:
            hallazgos[f"(descarte sin motivo) {cita}"] = "el extractor no supo clasificarlo"
    CONTABILIDAD.update(sitios=len(todos), con_esquema=sum(len(sitios[t]) for t in esquemas),
                        en_hallazgo=len(todos) - sum(len(sitios[t]) for t in esquemas))
    return esquemas, hallazgos


CONTABILIDAD: dict[str, int] = {}


def _texto(esquema: dict) -> str:
    return json.dumps(esquema, ensure_ascii=False, indent=2) + "\n"


def cmd_extraer(verificar: bool) -> int:
    esquemas, hallazgos = extraer()
    actuales = {p.stem: p.read_text(encoding="utf-8") for p in DESTINO.glob("*.json")} if DESTINO.is_dir() else {}
    nuevos = {t: _texto(e) for t, e in esquemas.items()}
    if verificar:
        difieren = sorted(set(actuales) ^ set(nuevos) | {t for t in nuevos if actuales.get(t) != nuevos[t]})
        for t in difieren:
            print(f"DERIVA {t}")
        mudos = [k for k in hallazgos if k.startswith("(descarte sin motivo)")]
        for k in mudos:
            print(f"MUDO {k}")
        print(f"extraer --verificar: {len(nuevos)} esquemas en el codigo, {len(actuales)} en disco, {len(difieren)} con deriva, "
              f"{len(mudos)} descartes sin motivo")
        return 1 if difieren or mudos else 0
    DESTINO.mkdir(parents=True, exist_ok=True)
    for viejo in set(actuales) - set(nuevos):
        (DESTINO / f"{viejo}.json").unlink()
    for t, txt in nuevos.items():
        (DESTINO / f"{t}.json").write_text(txt, encoding="utf-8")
    for clave, motivo in sorted(hallazgos.items()):
        print(f"SIN_PAYLOAD_ESTABLE {clave}: {motivo}")
    tipos_h = sum(1 for k in hallazgos if not k.startswith("("))
    print(f"extraer: {len(nuevos)} esquemas escritos en {DESTINO.relative_to(R)}, {len(hallazgos)} hallazgos sin payload "
          f"estable ({tipos_h} tipos nombrados + {len(hallazgos) - tipos_h} sitios sin tipo literal)")
    c = CONTABILIDAD
    print(f"extraer: {c['sitios']} sitios `new EventoDominio(` = {c['con_esquema']} con esquema + {c['en_hallazgo']} en hallazgo")
    return 0


def _pedir(metodo: str, url: str, cuerpo: dict | None = None) -> tuple[int, dict]:
    datos = json.dumps(cuerpo).encode() if cuerpo is not None else None
    req = urllib.request.Request(url, data=datos, method=metodo, headers={"Content-Type": CT, "Accept": CT})
    try:
        with urllib.request.urlopen(req, timeout=15) as r:
            return r.status, json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read() or b"{}")


def cmd_registrar(registry: str) -> int:
    fallos = 0
    archivos = sorted(DESTINO.glob("*.json"))
    for p in archivos:
        subject = f"aportaya.{p.stem}-value"
        st, cfg = _pedir("PUT", f"{registry}/config/{subject}", {"compatibility": "BACKWARD"})
        if st != 200:
            print(f"FALLO config {subject}: HTTP {st} {cfg}")
            fallos += 1
            continue
        st, res = _pedir("POST", f"{registry}/subjects/{subject}/versions",
                         {"schemaType": "JSON", "schema": p.read_text(encoding="utf-8")})
        if st != 200:
            print(f"FALLO registro {subject}: HTTP {st} {res}")
            fallos += 1
            continue
        print(f"OK {subject} id={res.get('id')} compat={cfg.get('compatibility')}")
    print(f"registrar: {len(archivos) - fallos}/{len(archivos)} subjects registrados con BACKWARD")
    return 1 if fallos else 0


def main() -> int:
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    ex = sub.add_parser("extraer")
    ex.add_argument("--verificar", action="store_true")
    rg = sub.add_parser("registrar")
    rg.add_argument("--registry", default="http://schema-registry:8081")
    a = ap.parse_args()
    return cmd_extraer(a.verificar) if a.cmd == "extraer" else cmd_registrar(a.registry.rstrip("/"))


if __name__ == "__main__":
    sys.exit(main())
