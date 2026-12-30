#!/usr/bin/env python3
"""
Esquemas de los eventos de dominio en el Schema Registry (H5.S1.M2, lote G, ADR-064).

    python3 scripts/registrar_esquemas.py extraer [--verificar]   # codigo -> contratos/esquemas-eventos/*.json
    python3 scripts/registrar_esquemas.py tipos                   # tipo<TAB>sitio<TAB>via<TAB>literal
    python3 scripts/registrar_esquemas.py registrar --registry http://schema-registry:8081

`extraer` lee el codigo (nunca inventa). Recorre TODO `new EventoDominio(` de `servicios/*/src/main/java` (sin
comentarios: se blanquean antes, conservando las lineas) y resuelve el TIPO de cada sitio a los literales que puede tomar:

- literal `"x.y"` o constante `static final String X = "x.y"` del mismo archivo;
- ternario `c ? "x.a" : "x.b"` y `switch` con ramas literales: todos los literales de las ramas;
- variable local: lo que se le asigna en el metodo; parametro del metodo: el argumento de cada llamada al metodo (mismo
  archivo, o archivos del mismo servicio que nombran la clase), hasta 3 saltos;
- `x.metodo()` de un enum: los literales de las constantes del enum del TIPO DECLARADO de `x` (parametro, local o
  campo), y solo de ese enum; si el tipo no se lee o nombra mas de un enum candidato, DESCARTE (REV-G2 ronda 2);
- `e.tipo()` de un `EventoDominio e` (un aviso que se vuelve a publicar): los tipos de cada `new EventoDominio(` del que
  puede venir `e`, siguiendo parametros, componentes de un `record` y metodos que lo devuelven. Su carga es la del
  original mas lo que se le agrega con `put("clave", …)`. Si alguno de los origenes no se lee, DESCARTE.

Si no puede resolver un sitio (o la llamada no se lee, o no tiene 5 argumentos, o el tipo no es `<modulo>.<evento>`), el
sitio sale como `DESCARTE <archivo:linea>: <motivo>`: NUNCA se salta en silencio (REV-G). `sitios leidos = resueltos +
descartes` y `--verificar` falla si hay algun descarte. `tipos` lista cada (tipo, sitio): es la fuente del inventario M1.

Con la carga `Map.of(...)` LITERAL de cada sitio arma un JSON Schema (draft-07):

- `properties` y `required` = las claves del `Map.of`. `Map.of` rechaza valores nulos
  (https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/Map.html#unmodifiable), asi que toda clave
  esta siempre presente: por eso son obligatorias.
- tipo del valor, solo cuando el codigo lo dice sin ambiguedad: `x.toString()`, `String.valueOf(x)`, `x.name()`,
  literales de texto y constantes `static final String` del mismo archivo -> `string`; `true`/`false`/`!x` -> `boolean`.
  Cualquier otra expresion queda SIN restriccion de tipo (`{}`): adivinar el tipo de una variable por su nombre es inventar.
- `additionalProperties: false`: la carga es un `Map.of` cerrado, no lleva otras claves.
- `Map.ofEntries(Map.entry("clave", valor), …)` se lee igual: es la forma literal cuando pasan de diez claves.

Si un tipo se emite desde varios sitios (incluidos los de tipo calculado) con claves distintas, o en algun sitio su carga
no es un `Map.of` literal, NO se escribe esquema: se lista como hallazgo `SIN_PAYLOAD_ESTABLE` con las citas. Si ese
esquema ya esta en disco, esta escrito a mano y se CONSERVA mientras alguien emita el tipo (sale como `A MANO`): borrarlo
dejaria sin contrato un evento vivo. Lo que el codigo si dice se comprueba igual: cada sitio con claves literales tiene que
traer todas las obligatorias y ninguna que no este declarada; si no, es deriva. Se borra cuando nadie lo emite.

Lo mismo con el tipo de un dato: donde el codigo no lo dice (`{}`), vale el que esta escrito a mano en el esquema.
Ese tipo no lo comprueba nadie: sale listado en `docs/auditoria-produccion/esquemas-sin-confirmar.json`, igual que los
esquemas `A MANO` de los que el codigo no dice ni las claves. Las dos listas tienen un tope que solo baja: si el codigo
deja de decir un tipo, o nace otro esquema sin comparar, es FALLA.

`--verificar` no escribe: compara lo extraido con lo que hay en disco y sale 1 si difieren (deriva codigo <-> esquemas)
o si hay algun DESCARTE.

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
SIN_CONFIRMAR = R / "docs/auditoria-produccion/esquemas-sin-confirmar.json"
LISTAS_SIN_CONFIRMAR = ("tipos_sin_confirmar", "a_mano_sin_comparar")
TIPO = re.compile(r"^[a-z_]+\.[a-z_]+$")
CT = "application/vnd.schemaregistry.v1+json"


def _tipo_de(expr: str, constantes: dict[str, str]) -> dict:
    e = re.sub(r"\s+", " ", expr).strip()
    if e in constantes or re.fullmatch(r'"(?:[^"\\]|\\.)*"', e):
        return {"type": "string"}
    # La negacion de un nombre o de una llamada sin argumentos solo puede ser un booleano.
    if e in ("true", "false") or re.fullmatch(r"![\w.]+(\(\))?", e):
        return {"type": "boolean"}
    if e.endswith((".toString()", ".name()")) or e.startswith("String.valueOf("):
        return {"type": "string"}
    if e.replace(" ", "").endswith(".map(UUID::toString).toList()"):
        return {"type": "array", "items": {"type": "string"}}
    return {}



_CONSTANTE = re.compile(r'\bstatic\s+final\s+String\s+([A-Z][A-Z0-9_]*)\s*=\s*"((?:[^"\\]|\\.)*)"\s*;')
_NO_METODO = {"if", "for", "while", "switch", "catch", "synchronized", "return", "new", "else", "try", "do"}
_PROFUNDIDAD = 3


def _blanquear_comentarios(texto: str) -> str:
    """Reemplaza `// ...` y `/* ... */` por espacios (conserva saltos de linea: los numeros de linea no se mueven).

    Respeta textos `"..."`, bloques `\"\"\"...\"\"\"` y caracteres `'x'`: una `//` dentro de un texto no es comentario.
    """
    out, i, n = list(texto), 0, len(texto)
    while i < n:
        if texto.startswith('"""', i):
            fin = texto.find('"""', i + 3)
            i = n if fin < 0 else fin + 3
        elif texto[i] in "\"'":
            q, i = texto[i], i + 1
            while i < n and texto[i] != q and texto[i] != "\n":
                i += 2 if texto[i] == "\\" else 1
            i += 1
        elif texto.startswith("//", i):
            while i < n and texto[i] != "\n":
                out[i] = " "
                i += 1
        elif texto.startswith("/*", i):
            fin = texto.find("*/", i + 2)
            fin = n if fin < 0 else fin + 2
            for j in range(i, fin):
                if out[j] != "\n":
                    out[j] = " "
            i = fin
        else:
            i += 1
    return "".join(out)


def _argumentos(texto: str, inicio: int) -> tuple[list[str], int]:
    """Parte `( a, b(c, d), "e,f", ',' )` desde el `(` en `inicio` en sus argumentos de primer nivel.

    Espera texto SIN comentarios (`_blanquear_comentarios`): una coma dentro de un `// comentario` partia el argumento
    (REV-G: `CU18RegistrarCuentaDestino.java:127`, `EnrolarTotp.java:110`).
    """
    prof, actual, args, i = 0, [], [], inicio
    while i < len(texto):
        c = texto[i]
        if c in "\"'":
            fin = i + 1
            while fin < len(texto) and texto[fin] != c:
                fin += 2 if texto[fin] == "\\" else 1
            actual.append(texto[i:fin + 1])
            i = fin + 1
            continue
        if c in "([{":
            prof += 1
            if prof > 1:
                actual.append(c)
        elif c in ")]}":
            prof -= 1
            if prof == 0:
                args.append(re.sub(r"\s+", " ", "".join(actual)).strip())
                return args, i
            actual.append(c)
        elif c == "," and prof == 1:
            args.append(re.sub(r"\s+", " ", "".join(actual)).strip())
            actual = []
        else:
            actual.append(c)
        i += 1
    raise ValueError("parentesis sin cerrar")


def _nivel_superior(expr: str, separador: str) -> int:
    """Posicion del primer `separador` de un caracter fuera de textos y parentesis, o -1."""
    prof, i = 0, 0
    while i < len(expr):
        c = expr[i]
        if c in "\"'":
            fin = i + 1
            while fin < len(expr) and expr[fin] != c:
                fin += 2 if expr[fin] == "\\" else 1
            i = fin + 1
            continue
        if c in "([{":
            prof += 1
        elif c in ")]}":
            prof -= 1
        elif c == separador and prof == 0:
            return i
        i += 1
    return -1


class _Fuente:
    def __init__(self, archivo: pathlib.Path):
        self.archivo = archivo
        self.rel = archivo.relative_to(R).as_posix()
        self.texto = _blanquear_comentarios(archivo.read_text(encoding="utf-8", errors="replace"))
        self.constantes = dict(_CONSTANTE.findall(self.texto))
        self.servicio = self.rel.split("/")[1]

    def cita(self, pos: int) -> str:
        return f"{self.rel}:{self.texto.count(chr(10), 0, pos) + 1}"

    def metodo_que_contiene(self, pos: int):
        """(nombre, parametros, inicio_del_cuerpo, pos_de_la_declaracion) del metodo cuyo cuerpo contiene `pos`."""
        pila, i, t = [], 0, self.texto
        while i < pos:
            c = t[i]
            if c in "\"'":
                fin = i + 1
                while fin < len(t) and t[fin] != c and t[fin] != "\n":
                    fin += 2 if t[fin] == "\\" else 1
                i = fin + 1
                continue
            if c == "{":
                pila.append(i)
            elif c == "}" and pila:
                pila.pop()
            i += 1
        for llave in reversed(pila):
            cabecera = t[max(0, llave - 2000):llave]
            m = re.search(r"\b(\w+)\s*\(([^()]*(?:\([^()]*\)[^()]*)*)\)\s*(?:throws\s+[\w.,\s]+)?$", cabecera)
            if not m or m.group(1) in _NO_METODO:
                continue
            antes = cabecera[:m.start()].rstrip()
            if antes.endswith("new") or antes.endswith("->"):
                continue
            lista = m.group(2)
            while re.search(r"<[^<>]*>", lista):
                lista = re.sub(r"<[^<>]*>", "", lista)  # `Map<String, Object> x`: la coma del generico no separa
            params = []
            for p in (lista.split(",") if lista.strip() else []):
                nombre = re.findall(r"\w+", re.sub(r"@\w+(\([^)]*\))?", "", p))
                params.append(nombre[-1] if nombre else "")
            return m.group(1), params, llave, llave - len(cabecera) + m.start()
        return None


class _Rastreo:
    """Resuelve el TIPO de un `new EventoDominio(...)` a los literales que puede tomar, con la cita de cada uno."""

    def __init__(self, fuentes: list[_Fuente]):
        self.fuentes = fuentes
        self.por_servicio: dict[str, list[_Fuente]] = {}
        for f in fuentes:
            self.por_servicio.setdefault(f.servicio, []).append(f)

    def resolver(self, expr: str, f: _Fuente, pos: int, prof: int = 0) -> tuple[list[tuple[str, str]], str, str]:
        """-> (lista de (tipo, cita), via, motivo_si_no_se_resolvio)."""
        e = expr.strip()
        while e.startswith("(") and e.endswith(")") and _nivel_superior(e[1:-1], ")") < 0:
            e = e[1:-1].strip()
        lit = re.fullmatch(r'"((?:[^"\\]|\\.)*)"', e)
        if lit:
            return [(lit.group(1), f.cita(pos))], "literal", ""
        if e in f.constantes:
            return [(f.constantes[e], f.cita(pos))], "constante", ""
        q = _nivel_superior(e, "?")
        if q >= 0:
            resto = e[q + 1:]
            dos = _nivel_superior(resto, ":")
            if dos < 0:
                return [], "", f"ternario sin ':' ({e[:60]})"
            tipos, motivos = [], []
            for rama in (resto[:dos], resto[dos + 1:]):
                t, _, mot = self.resolver(rama, f, pos, prof)
                tipos += t
                if mot:
                    motivos.append(mot)
            return (tipos, "ternario", "") if not motivos else ([], "", "; ".join(motivos))
        if _nivel_superior(e, "+") >= 0:
            return [], "", f"tipo armado por concatenacion ({e[:60]})"
        if prof >= _PROFUNDIDAD:
            return [], "", f"profundidad de rastreo agotada en {f.cita(pos)} ({e[:40]})"
        if e.startswith("switch"):
            ramas = re.findall(r'(?:->|\byield)\s*"((?:[^"\\]|\\.)*)"\s*;', e)
            if ramas and len(ramas) == len(re.findall(r"->|\byield\b", e)):
                return [(t, f.cita(pos)) for t in ramas], "switch", ""
            return [], "", f"switch con ramas no literales ({e[:60]})"
        if re.fullmatch(r"\w+", e):
            return self._identificador(e, f, pos, prof)
        enum = re.fullmatch(r"(\w+)\.(\w+)\(\)", e)
        if enum and enum.group(2) == "tipo" and _tipo_declarado(enum.group(1), f, pos) == "EventoDominio":
            origenes, motivo = self.origenes(enum.group(1), f, pos)
            tipos, motivos = [], [motivo] if motivo else []
            for g, args, en in origenes:
                t, _, mot = self.resolver(args[0], g, en, prof + 1)
                tipos += t
                if mot:
                    motivos.append(mot)
            return (tipos, "reemision", "") if tipos and not motivos else ([], "", "; ".join(motivos) or "reemision sin origen")
        if enum:
            return self._metodo_de_enum(enum.group(1), enum.group(2), f, pos)
        return [], "", f"expresion no resoluble ({e[:60]})"

    def _identificador(self, nombre: str, f: _Fuente, pos: int, prof: int):
        metodo = f.metodo_que_contiene(pos)
        if metodo:
            _, params, cuerpo, decl = metodo
            asignaciones = [m for m in re.finditer(rf"(?<![\w.]){re.escape(nombre)}\s*=(?!=)", f.texto[cuerpo:pos])]
            if asignaciones:
                tipos, motivos = [], []
                for a in asignaciones:
                    ini = cuerpo + a.end()
                    fin = ini + _nivel_superior(f.texto[ini:pos] + ";", ";")
                    t, _, mot = self.resolver(f.texto[ini:fin], f, ini, prof + 1)
                    tipos += t
                    if mot:
                        motivos.append(mot)
                return (tipos, "variable local", "") if tipos and not motivos else ([], "", "; ".join(motivos) or "variable sin asignacion legible")
            if nombre in params:
                return self._llamadas(metodo[0], params.index(nombre), len(params), f, decl, prof)
        return [], "", f"identificador `{nombre}` no es literal, constante, variable local ni parametro"

    def origenes(self, expr: str, f: _Fuente, pos: int, prof: int = 0) -> tuple[list[tuple[_Fuente, list[str], int]], str]:
        """Los `new EventoDominio(...)` de los que puede venir el evento `expr`: [(fuente, argumentos, posicion)], motivo.

        Todo o nada: si una sola de las procedencias no se lee, devuelve el motivo y el sitio termina en DESCARTE.
        """
        e = expr.strip()
        if prof > 2 * _PROFUNDIDAD:
            return [], f"profundidad de rastreo agotada en {f.cita(pos)} ({e[:40]})"
        directo = re.match(r"new EventoDominio\s*\(", e)
        if directo:
            args, fin = _argumentos(e, directo.end() - 1)
            return ([(f, args, pos)], "") if len(args) == 5 and fin == len(e) - 1 else ([], f"evento no legible ({e[:60]})")
        siguientes: list[tuple[str, _Fuente, int]] = []
        componente = re.fullmatch(r"(\w+)\.(\w+)\(\)", e)
        llamada = re.match(r"(?:([A-Z]\w*)\.)?([a-z]\w*)\s*\(", e)
        if re.fullmatch(r"\w+", e):
            metodo = f.metodo_que_contiene(pos)
            if not metodo or e not in metodo[1]:
                return [], f"el evento `{e}` no es un parametro del metodo en {f.cita(pos)}"
            args, motivo = self._argumentos_de(metodo[0], metodo[1].index(e), len(metodo[1]), f)
            siguientes = args
        elif componente and _tipo_declarado(componente.group(1), f, pos):
            siguientes, motivo = self._construcciones(_tipo_declarado(componente.group(1), f, pos), componente.group(2), f)
        elif llamada and _argumentos(e, llamada.end() - 1)[1] == len(e) - 1:
            siguientes, motivo = self._retornos(llamada.group(1), llamada.group(2), len(_argumentos(e, llamada.end() - 1)[0]), f)
        else:
            return [], f"procedencia del evento no legible ({e[:60]})"
        if motivo or not siguientes:
            return [], motivo or f"el evento `{e[:40]}` no viene de ningun lado"
        todos = []
        for sig, g, en in siguientes:
            hallados, motivo = self.origenes(sig, g, en, prof + 1)
            if motivo:
                return [], motivo
            todos += hallados
        return todos, ""

    def _construcciones(self, registro: str, componente: str, f: _Fuente):
        """Lo que recibe el componente `componente` en cada `new <registro>(...)`; el `record` tiene que estar en el archivo."""
        decl = re.search(rf"\brecord\s+{re.escape(registro)}\s*\(", f.texto)
        if not decl:
            return [], f"`{registro}` no es un record de {f.rel}"
        partes = [re.findall(r"\w+", c) for c in _argumentos(f.texto, decl.end() - 1)[0]]
        nombres = [c[-1] for c in partes]
        if componente not in nombres or partes[nombres.index(componente)][-2] != "EventoDominio":
            return [], f"`{registro}.{componente}()` no es un EventoDominio"
        privado = re.search(r"\bprivate\s+(?:static\s+)?$", f.texto[:decl.start()])
        donde = [f] if privado else self.por_servicio[f.servicio]
        return [(_argumentos(g.texto, m.end() - 1)[0][nombres.index(componente)], g, m.start())
                for g in donde for m in re.finditer(rf"\bnew\s+(?:\w+\.)?{re.escape(registro)}\s*\(", g.texto)], ""

    def _retornos(self, clase: str | None, metodo: str, aridad: int, f: _Fuente):
        """Lo que devuelve cada `return` de `static EventoDominio metodo(...)` de la clase (la del archivo si no se nombra)."""
        fuentes = [g for g in self.por_servicio[f.servicio] if g.archivo.stem == clase] if clase else [f]
        if len(fuentes) != 1:
            return [], f"{len(fuentes)} archivos para la clase `{clase}`"
        g, hallados = fuentes[0], []
        for m in re.finditer(rf"\bEventoDominio\s+{re.escape(metodo)}\s*\(", g.texto):
            params, fin = _argumentos(g.texto, m.end() - 1)
            if len([p for p in params if p]) != aridad:
                continue
            llave = g.texto.index("{", fin)
            cierre = _cierre_de_llave(g.texto, llave)
            for d in re.finditer(r"\breturn\b", g.texto[llave:cierre]):
                ini = llave + d.end()
                hallados.append((g.texto[ini:ini + _nivel_superior(g.texto[ini:cierre], ";")], g, ini))
        return hallados, "" if hallados else f"no se encontro `EventoDominio {metodo}(...)` con {aridad} argumentos en {g.rel}"

    def _es_de_otra_clase(self, antes: str, metodo: str, clase: str, f: _Fuente) -> bool:
        """`Otra.metodo(`: no llama al nuestro si `Otra` es una clase del servicio que declara el suyo."""
        m = re.search(r"\b([A-Z]\w*)\s*\.\s*$", antes)
        if not m or m.group(1) == clase:
            return False
        return any(re.search(rf"\bstatic\s+[\w.<>,\s]*\b{re.escape(metodo)}\s*\(", g.texto)
                   for g in self.por_servicio[f.servicio] if g.archivo.stem == m.group(1))

    def _llamadas(self, metodo: str, indice: int, aridad: int, f: _Fuente, decl: int, prof: int):
        argumentos, motivo = self._argumentos_de(metodo, indice, aridad, f)
        if motivo and not argumentos:
            return [], "", motivo
        tipos, motivos = [], [motivo] if motivo else []
        for expr, g, en in argumentos:
            t, _, mot = self.resolver(expr, g, en, prof + 1)
            tipos += t
            if mot:
                motivos.append(mot)
        return ([], "", "; ".join(motivos)) if motivos else (tipos, "parametro", "")

    def _argumentos_de(self, metodo: str, indice: int, aridad: int, f: _Fuente) -> tuple[list[tuple[str, _Fuente, int]], str]:
        """El argumento `indice` de cada llamada al metodo de la clase de `f`: [(expresion, fuente, posicion)], motivo."""
        clase = f.archivo.stem
        candidatas = [g for g in self.por_servicio[f.servicio] if g is f or re.search(rf"\b{re.escape(clase)}\b", g.texto)]
        hallados, motivos = [], []
        for g in candidatas:
            for m in re.finditer(rf"(?<![\w]){re.escape(metodo)}\s*\(", g.texto):
                antes = g.texto[max(0, m.start() - 120):m.start()]
                if (re.search(r"(?:\bvoid|\bString|\b[A-Z][\w.]*(?:<[^()]*>)?)\s+$", antes)
                        and not re.search(r"\b(?:return|new|throw|else)\s+$", antes)):
                    continue  # es una declaracion del metodo, no una llamada
                if self._es_de_otra_clase(antes, metodo, clase, f):
                    continue
                try:
                    args, _ = _argumentos(g.texto, m.end() - 1)
                except ValueError:
                    motivos.append(f"llamada a {metodo} sin cerrar en {g.cita(m.start())}")
                    continue
                if len(args) != aridad:
                    continue
                hallados.append((args[indice], g, m.start()))
        if not hallados and not motivos:
            return [], f"parametro de `{metodo}` sin llamadas con {aridad} argumentos"
        return hallados, "; ".join(motivos)

    def _metodo_de_enum(self, receptor: str, metodo: str, f: _Fuente, pos: int):
        """`receptor.metodo()`: las constantes del enum del TIPO DECLARADO de `receptor`, y solo de ese enum.

        REV-G2 ronda 2: en `identidad` hay dos `enum Accion` con `String tipoDeEvento()` (`HechoDeAcceso.Accion` y
        `BitacoraDeCuenta.Accion`); tomar la union de todos los enums del servicio le atribuia a cada sitio los tipos
        del otro. Si el tipo del receptor no se lee, o nombra mas de un enum candidato, el sitio es DESCARTE.
        """
        tipo = _tipo_declarado(receptor, f, pos)
        if not tipo:
            return [], "", f"tipo declarado de `{receptor}` no legible en {f.cita(pos)} (`{receptor}.{metodo}()`)"
        partes = tipo.split(".")
        simple, externa = partes[-1], (partes[-2] if len(partes) > 1 else None)
        candidatos = []
        for g in self.por_servicio[f.servicio]:
            for m in re.finditer(rf"\benum\s+{re.escape(simple)}\b[^{{;]*\{{", g.texto):
                ini = m.end() - 1
                fin = _cierre_de_llave(g.texto, ini)
                if fin > ini and re.search(rf"\bString\s+{re.escape(metodo)}\s*\(\s*\)", g.texto[ini:fin]):
                    candidatos.append((g, ini, fin))
        if externa and externa[0].isupper():
            elegidos = [c for c in candidatos if c[0].archivo.stem == externa]
        elif externa:
            elegidos = [c for c in candidatos if c[0].archivo.stem == simple]
        else:
            # Orden de Java (JLS 6.4.1): el del propio archivo, despues el import de tipo simple, y recien despues el
            # archivo homonimo del paquete (REV-G3 O-1: con el homonimo antes, `import X.Accion;` + `Accion.java`
            # elegia en silencio el top-level).
            elegidos = ([c for c in candidatos if c[0] is f]
                        or [c for c in candidatos
                            if re.search(rf"\bimport\s+[\w.]*\b{re.escape(c[0].archivo.stem)}\.{re.escape(simple)}\s*;", f.texto)]
                        or [c for c in candidatos if c[0].archivo.stem == simple])
        if len(elegidos) != 1:
            return [], "", (f"`{receptor}` es `{tipo}`: {len(elegidos)} de {len(candidatos)} enums con `String {metodo}()` "
                            f"en el servicio (se exige exactamente 1)")
        g, ini, fin = elegidos[0]
        constantes = g.texto[ini + 1:fin]
        corte = _nivel_superior(constantes + ";", ";")  # las constantes van antes del primer `;` del cuerpo
        tipos = [(m.group(1), g.cita(ini + 1 + m.start(1)))
                 for m in re.finditer(r'(?:^|,)\s*[A-Z][A-Z0-9_]*\s*\(\s*"([^"]+)"', constantes[:corte])]
        if not tipos:
            return [], "", f"enum `{tipo}` sin constantes con literal en {g.rel}"
        return tipos, "enum", ""


def _cierre_de_llave(texto: str, llave: int) -> int:
    """Posicion de la `}` que cierra la `{` en `llave` (saltando textos y caracteres); -1 si no cierra."""
    nivel, i = 0, llave
    while i < len(texto):
        c = texto[i]
        if c in "\"'":
            fin = i + 1
            while fin < len(texto) and texto[fin] != c and texto[fin] != "\n":
                fin += 2 if texto[fin] == "\\" else 1
            i = fin + 1
            continue
        if c == "{":
            nivel += 1
        elif c == "}":
            nivel -= 1
            if nivel == 0:
                return i
        i += 1
    return -1


def _tipo_declarado(nombre: str, f: _Fuente, pos: int) -> str | None:
    """Tipo con el que se declara `nombre` (parametro o local del metodo que contiene `pos`; si no, campo del archivo).
    `var` o una declaracion que no se lee -> None (no se adivina)."""
    decl = rf"\b([A-Z]\w*(?:\.[A-Z]\w*)*)(?:<[^()]*?>)?\s+{re.escape(nombre)}\s*(?=[=,);:])"
    metodo = f.metodo_que_contiene(pos)
    if metodo:
        hallados = list(re.finditer(decl, f.texto[metodo[3]:pos]))
        if hallados:
            return hallados[-1].group(1)
    campo = re.search(rf"(?:(?:private|protected|public|static|final)\s+)+{decl[2:]}", f.texto)
    return campo.group(1) if campo else None


def fuentes_main() -> list[_Fuente]:
    return [_Fuente(a) for a in sorted(SERVICIOS.glob("*/src/main/java/**/*.java"))]


def sitios(fuentes: list[_Fuente] | None = None) -> tuple[list[dict], list[dict], int]:
    """Todo `new EventoDominio(` de `servicios/*/src/main`: o se resuelve a sus tipos, o queda como DESCARTE con motivo.

    -> (sitios resueltos, descartes, ocurrencias dentro de comentarios). Invariante: resueltos + descartes = sitios.
    """
    fuentes = fuentes if fuentes is not None else fuentes_main()
    rastreo = _Rastreo(fuentes)
    resueltos, descartes, comentadas = [], [], 0
    for f in fuentes:
        crudo = f.archivo.read_text(encoding="utf-8", errors="replace")
        comentadas += len(re.findall(r"new EventoDominio\s*\(", crudo)) - len(re.findall(r"new EventoDominio\s*\(", f.texto))
        for m in re.finditer(r"new EventoDominio\s*\(", f.texto):
            cita = f.cita(m.start())
            try:
                args, _ = _argumentos(f.texto, m.end() - 1)
            except ValueError as e:
                descartes.append({"cita": cita, "motivo": f"no se pudo leer la llamada: {e}"})
                continue
            if len(args) != 5:
                descartes.append({"cita": cita, "motivo": f"{len(args)} argumentos (el record tiene 5)"})
                continue
            tipos, via, motivo = rastreo.resolver(args[0], f, m.start())
            if motivo or not tipos:
                descartes.append({"cita": cita, "motivo": f"tipo no resuelto: {motivo or 'sin literales'}"})
                continue
            malos = [t for t, _ in tipos if not TIPO.match(t)]
            if malos:
                descartes.append({"cita": cita, "motivo": f"tipo que no cumple <modulo>.<evento>: {', '.join(malos)}"})
                continue
            sitio = {"cita": cita, "tipos": tipos, "via": via, "carga": args[3], "fuente": f}
            if via == "reemision":
                sitio["cargas"] = _cargas_de_la_reemision(rastreo, args, f, m.start())
            resueltos.append(sitio)
    return resueltos, descartes, comentadas


def _agregadas(variable: str, original: str, f: _Fuente, pos: int) -> tuple[dict | None, str]:
    """Lo que se le suma a la copia de la carga original: `variable = new HashMap<>(original.carga())` y sus `put`.

    Cualquier otro uso de la variable antes de publicarla, o un `put` que depende de una condicion, no se lee: no se adivina.
    """
    metodo = f.metodo_que_contiene(pos)
    cuerpo = f.texto[metodo[2] + 1:pos] if metodo else ""
    copia = re.search(rf"\b{re.escape(variable)}\s*=\s*new\s+(?:Linked)?HashMap<>\({re.escape(original)}\.carga\(\)\)\s*;", cuerpo)
    if not copia:
        return None, f"carga no literal ({variable})"
    resto, props = cuerpo[copia.end():], {}
    puestos = list(re.finditer(rf"\b{re.escape(variable)}\.put\s*\(", resto))
    if len(puestos) != len(re.findall(rf"\b{re.escape(variable)}\b", resto)):
        return None, f"la carga `{variable}` se cambia de una forma que no se lee"
    for m in puestos:
        args, _ = _argumentos(resto, m.end() - 1)
        clave = re.fullmatch(r'"([^"]+)"', args[0])
        previo = resto[:m.start()].rstrip()
        if not clave or resto[:m.start()].count("{") != resto[:m.start()].count("}") or not (previo == "" or previo[-1] in ";}"):
            return None, f"`{variable}.put` con condicion o clave no literal"
        props[clave.group(1)] = _tipo_de(args[1], f.constantes)
    return props, ""


def _cargas_de_la_reemision(rastreo: _Rastreo, args: list[str], f: _Fuente, pos: int) -> dict[str, list[tuple[dict | None, str]]]:
    """Por cada tipo que se vuelve a publicar, las claves de cada original mas las agregadas."""
    original = args[0].split(".")[0]
    extra, motivo = _agregadas(args[3], original, f, pos)
    cargas: dict[str, list[tuple[dict | None, str]]] = {}
    for g, suyos, en in rastreo.origenes(original, f, pos)[0]:
        props, mot = _props(suyos[3], g.constantes)
        junta = None if extra is None or props is None else {**props, **extra}
        for tipo, _ in rastreo.resolver(suyos[0], g, en)[0]:
            cargas.setdefault(tipo, []).append((junta, motivo or mot))
    return cargas


def _props(carga: str, constantes: dict[str, str]) -> tuple[dict | None, str]:
    if carga.startswith("Map.ofEntries("):
        # La forma literal para mas de diez claves: cada argumento es un `Map.entry(clave, valor)`.
        pares = []
        for entrada in (e for e in _argumentos(carga, carga.index("("))[0] if e):
            if not entrada.startswith("Map.entry("):
                return None, f"entrada no literal ({entrada[:40]})"
            pares += _argumentos(entrada, entrada.index("("))[0]
    elif carga.startswith("Map.of("):
        pares, _ = _argumentos(carga, carga.index("("))
    else:
        return None, f"carga no literal ({carga[:40]})"
    pares = [p for p in pares if p]
    if len(pares) % 2:
        return None, "Map.of impar"
    props = {}
    for k, v in zip(pares[0::2], pares[1::2]):
        clave = re.fullmatch(r'"([^"]+)"', k)
        if not clave:
            return None, "clave no literal"
        props[clave.group(1)] = _tipo_de(v, constantes)
    return props, ""


def a_mano(tipo: str, claves_por_sitio: list[set[str]], actual: dict | None) -> dict | None:
    """El esquema escrito a mano de un tipo sin payload estable, o None si no hay o si contradice al codigo."""
    if actual is None:
        return None
    declaradas, obligatorias = set(actual["properties"]), set(actual["required"])
    return actual if all(obligatorias <= claves <= declaradas for claves in claves_por_sitio) else None


def sin_confirmar(tipo: str, props: dict, actual: dict | None) -> list[str]:
    """Los datos cuyo tipo dice el archivo y el codigo no: nada comprueba que sigan siendo eso."""
    previas = (actual or {}).get("properties", {})
    return [f"{tipo}.{k}" for k, v in props.items() if not v and previas.get(k)]


def comparar_sin_confirmar(ahora: dict[str, list[str]], declarado: dict) -> list[str]:
    """Lo que nadie confirma esta declarado uno por uno y con un tope que solo baja (como `sin_revisar`)."""
    mal = []
    for lista, vistos in ahora.items():
        previos, tope = declarado[lista], declarado[f"tope_{lista}"]
        mal += [f"{lista}: {x} no estaba declarado; que el codigo lo diga" for x in sorted(set(vistos) - set(previos))]
        mal += [f"{lista}: {x} ya no hace falta; `extraer` lo saca" for x in sorted(set(previos) - set(vistos))]
        if len(previos) != tope:
            mal.append(f"{lista}: tiene {len(previos)} y su tope es {tope}; el tope solo baja, y lo baja `extraer`")
    return mal


def bajar_sin_confirmar(ahora: dict[str, list[str]], declarado: dict) -> dict:
    """Saca lo que el codigo ya dice y baja el tope. Nunca agrega."""
    nuevo = dict(declarado)
    for lista, vistos in ahora.items():
        nuevo[lista] = [x for x in declarado[lista] if x in vistos]
        nuevo[f"tope_{lista}"] = min(declarado[f"tope_{lista}"], len(nuevo[lista]))
    return nuevo


def completar_tipos(esquema: dict, actual: dict | None) -> dict:
    """Donde el codigo no dice el tipo (`{}`), vale el que esta escrito en el esquema."""
    previas = (actual or {}).get("properties", {})
    esquema["properties"] = {k: v or previas.get(k, {}) for k, v in esquema["properties"].items()}
    return esquema


def en_disco() -> dict[str, dict]:
    return {p.stem: json.loads(p.read_text(encoding="utf-8")) for p in DESTINO.glob("*.json")} if DESTINO.is_dir() else {}


def extraer(actuales: dict[str, dict] | None = None, dudas: dict[str, list[str]] | None = None
            ) -> tuple[dict[str, dict], dict[str, str], list[dict], int]:
    """-> (esquemas, sin_payload_estable {tipo: motivo}, descartes [{cita, motivo}], sitios leidos).

    En `dudas` deja lo que el codigo no confirma (`LISTAS_SIN_CONFIRMAR`)."""
    dudas = {} if dudas is None else dudas
    dudas.update({lista: [] for lista in LISTAS_SIN_CONFIRMAR})
    actuales = en_disco() if actuales is None else actuales
    resueltos, descartes, _ = sitios()
    por_tipo: dict[str, list[tuple[str, dict | None, str]]] = {}
    for s in resueltos:
        via = "" if s["via"] in ("literal", "constante") else f" (tipo por {s['via']})"
        cargas = s.get("cargas") or {t: [_props(s["carga"], s["fuente"].constantes)] for t, _ in s["tipos"]}
        for tipo, lecturas in cargas.items():
            for props, motivo in lecturas:
                por_tipo.setdefault(tipo, []).append((s["cita"], props, motivo + via if motivo else ""))
    esquemas: dict[str, dict] = {}
    hallazgos: dict[str, str] = {}
    for tipo, lista in sorted(por_tipo.items()):
        malos = [f"{mot} en {c}" for c, p, mot in lista if p is None]
        if malos or len({tuple(sorted(p)) for _, p, _ in lista}) > 1:
            hallazgos[tipo] = "; ".join(malos) or "claves distintas segun el sitio: " + "; ".join(c for c, _, _ in lista)
            conservado = a_mano(tipo, [set(p) for _, p, _ in lista if p is not None], actuales.get(tipo))
            if conservado:
                esquemas[tipo] = conservado
                if all(p is None for _, p, _ in lista):
                    dudas["a_mano_sin_comparar"].append(tipo)
            continue
        props: dict[str, dict] = {}
        for _, p, _ in lista:
            for k, v in p.items():
                if k in props and props[k] != v:
                    props[k] = {}  # dos sitios no coinciden en el tipo: no se restringe
                else:
                    props.setdefault(k, v)
        dudas["tipos_sin_confirmar"] += sin_confirmar(tipo, props, actuales.get(tipo))
        esquemas[tipo] = completar_tipos({
            "$schema": "http://json-schema.org/draft-07/schema#",
            "title": tipo,
            # Sin numero de linea: moverse una linea no es un cambio de contrato ni merece una version nueva.
            "description": "Carga de aportaya." + tipo + ". Extraido de: "
            + ", ".join(sorted({c.rsplit(":", 1)[0] for c, _, _ in lista})),
            "type": "object",
            "properties": dict(sorted(props.items())),
            "required": sorted(props),
            "additionalProperties": False,
        }, actuales.get(tipo))
    return esquemas, hallazgos, descartes, len(resueltos) + len(descartes)


def _texto(esquema: dict) -> str:
    return json.dumps(esquema, ensure_ascii=False, indent=2) + "\n"


def cmd_extraer(verificar: bool) -> int:
    dudas: dict[str, list[str]] = {}
    esquemas, hallazgos, descartes, leidos = extraer(dudas=dudas)
    if not leidos:
        print("FALLA no se encontro ningun `new EventoDominio(` en servicios/: este control no miro nada.")
        return 1
    actuales = {p.stem: p.read_text(encoding="utf-8") for p in DESTINO.glob("*.json")} if DESTINO.is_dir() else {}
    nuevos = {t: _texto(e) for t, e in esquemas.items()}
    # Ningun sitio se pierde en silencio (REV-G): lo que no se pudo leer o resolver sale como DESCARTE con su cita.
    for d in descartes:
        print(f"DESCARTE {d['cita']}: {d['motivo']}")
    resumen = (f"sitios `new EventoDominio(` leidos={leidos} · resueltos={leidos - len(descartes)} · "
               f"descartes={len(descartes)} · tipos sin payload estable={len(hallazgos)}")
    if verificar:
        difieren = sorted(set(actuales) ^ set(nuevos) | {t for t in nuevos if actuales.get(t) != nuevos[t]})
        for t in difieren:
            porque = ("nadie lo emite" if t not in nuevos and t not in hallazgos else
                      "esta escrito a mano y el codigo ya no cumple sus claves" if t not in nuevos else
                      "falta el esquema" if t not in actuales else "el codigo cambio")
            print(f"FALLA DERIVA {t}: {porque}")
        declarado = json.loads(SIN_CONFIRMAR.read_text(encoding="utf-8"))
        sin_declarar = comparar_sin_confirmar(dudas, declarado)
        for m in sin_declarar:
            print(f"FALLA SIN CONFIRMAR {m}")
        print(resumen)
        print(" · ".join(f"{lista}={len(v)} (tope {declarado['tope_' + lista]})" for lista, v in dudas.items()))
        print(f"extraer --verificar: {len(nuevos)} esquemas en el codigo, {len(actuales)} en disco, {len(difieren)} con deriva")
        # Un descarte es un evento que el registro no ve: tan grave como la deriva.
        return 1 if difieren or descartes or sin_declarar else 0
    DESTINO.mkdir(parents=True, exist_ok=True)
    contradichos = sorted((set(actuales) - set(nuevos)) & set(hallazgos))
    for viejo in set(actuales) - set(nuevos) - set(hallazgos):
        (DESTINO / f"{viejo}.json").unlink()
    for t in contradichos:
        print(f"FALLA {t}: esta escrito a mano y el codigo ya no cumple sus claves; corregilo en {DESTINO.relative_to(R)}/{t}.json")
    for t, txt in nuevos.items():
        (DESTINO / f"{t}.json").write_text(txt, encoding="utf-8")
    # Solo baja: lo nuevo no se declara solo, lo tiene que decir el codigo.
    declarado = bajar_sin_confirmar(dudas, json.loads(SIN_CONFIRMAR.read_text(encoding="utf-8")))
    SIN_CONFIRMAR.write_text(json.dumps(declarado, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    sin_declarar = comparar_sin_confirmar(dudas, declarado)
    for m in sin_declarar:
        print(f"FALLA SIN CONFIRMAR {m}")
    for clave, motivo in sorted(hallazgos.items()):
        print(f"{'A MANO' if clave in nuevos else 'SIN_PAYLOAD_ESTABLE'} {clave}: {motivo}")
    print(resumen)
    print(f"extraer: {len(nuevos)} esquemas escritos en {DESTINO.relative_to(R)}, {len(hallazgos)} tipos sin payload estable")
    return 1 if descartes or contradichos or sin_declarar else 0


def cmd_tipos() -> int:
    """Una linea por (tipo emitido, sitio): `tipo<TAB>cita del new EventoDominio<TAB>via<TAB>cita del literal`."""
    resueltos, descartes, _ = sitios()
    for s in resueltos:
        for tipo, origen in s["tipos"]:
            print(f"{tipo}\t{s['cita']}\t{s['via']}\t{origen}")
    for d in descartes:
        print(f"DESCARTE {d['cita']}: {d['motivo']}", file=sys.stderr)
    return 1 if descartes else 0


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
    sub.add_parser("tipos")
    rg = sub.add_parser("registrar")
    rg.add_argument("--registry", default="http://schema-registry:8081")
    a = ap.parse_args()
    if a.cmd == "tipos":
        return cmd_tipos()
    return cmd_extraer(a.verificar) if a.cmd == "extraer" else cmd_registrar(a.registry.rstrip("/"))


if __name__ == "__main__":
    sys.exit(main())
