#!/usr/bin/env python3
"""
Cada operacion del contrato, probada con el rol REAL de su servicio (ADR-093).

    python3 scripts/verificar_rol_real.py              (resumen; falla si un servicio empeora)
    python3 scripts/verificar_rol_real.py --huecos     (ademas lista las operaciones sin prueba con rol real)
    python3 scripts/verificar_rol_real.py --bajar-tope (guarda los huecos actuales como tope; solo baja)
    python3 scripts/verificar_rol_real.py --self-test

El usuario del contenedor de pruebas es superusuario: omite las politicas de fila y los GRANT. Una operacion probada solo
con esa conexion puede estar en verde y responder 42501 en TEST. Por eso el codigo bajo prueba entra con `svc_*`
(`ComoElServicio.conRol`, `TransaccionesDePrueba.conRol`, o `SET ROLE svc_*` en las pruebas que levantan Spring). Dos controles:

  1. CONEXION. Una prueba no abre su propia conexion a la base (`new DriverManagerDataSource`, Hikari, `DriverManager`) y
     no le da al codigo la del dueno (`new Datos(dslFixtura)`). Las que ya lo hacian estan contadas en el tope.
  2. OPERACION. El caso de uso que llama el controlador de cada operacion lo llama tambien una prueba con rol real, o la
     operacion se pide por HTTP en una prueba con rol real. El vinculo es por TIPO y metodo, no por nombre de variable.

El tope (`docs/auditoria-produccion/rol-real-tope.json`) solo baja: una operacion nueva nace con su prueba. Es estatico: dice
que la prueba existe y con que rol corre; que pase lo dice `integrationTest`.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re
import sys
import tempfile

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from inventario_endpoints import relevar  # noqa: E402
from matriz_de_pruebas import normalizar_ruta, rutas_pedidas  # noqa: E402

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

RAIZ = pathlib.Path(__file__).resolve().parent.parent
TOPE = RAIZ / "docs" / "auditoria-produccion" / "rol-real-tope.json"

RE_ROL = re.compile(r"ComoElServicio\s*\.\s*servicio\(\)|(?:ComoElServicio|TransaccionesDePrueba)\s*\.\s*conRol\(\s*\"svc_|SET (?:LOCAL )?ROLE svc_|role=svc_")
RE_CONEXION = re.compile(r"new (?:DriverManagerDataSource|HikariDataSource)\(|DriverManager\.getConnection\(")
RE_DUENO_AL_CODIGO = re.compile(r"new Datos\(\s*(?:dslFixtura|dslDelDueno|[^;]*ComoElServicio\s*\.\s*dueno)")
RE_CLASE = re.compile(r"\bclass (\w+)(?:<[^>{]*>)?(?:\s+extends (\w+))?")
RE_CAMPO = re.compile(r"\b((?:[a-z_]\w*\.)*[A-Z]\w*)(?:<[^;=()]*>)?\s+([a-z]\w*)\s*(?=[;=,)])")
RE_PROVEEDOR = re.compile(r"\b(?:[a-z]\w*\.)*ObjectProvider<([^<>]+)>")
RE_VAR = re.compile(r"\bvar (\w+)\s*=\s*new (?:[a-z_]\w*\.)*([A-Z]\w*)\(")
RE_VAR_DE_METODO = re.compile(r"\bvar (\w+)\s*=\s*(\w+)\(")
RE_FABRICA = re.compile(r"\b([A-Z]\w*) (\w+)\([^(){};]*\)\s*(?:throws [\w., ]+)?\{")
RE_LLAMADA_A_FABRICA = re.compile(r"(?<![.\w])([a-z]\w*)\(")
RE_OPCIONAL = re.compile(r"\bvar (\w+)\s*=\s*[^;]*?\b([a-z]\w*)\s*\.\s*(?:getIfAvailable|getObject)\(\)\s*;")
RE_ESTATICA = re.compile(r"(?<![.\w])([A-Z]\w*)\s*\.\s*([a-z]\w*)\(")
RE_CONSTANTE = re.compile(r"^\s*(?:private |public |protected |static |final )*String\s+\w+\s*=\s*\"[^\"]*\"\s*;", re.M)
RE_LLAMADA = re.compile(r"\b([a-z]\w*)(?:\s*\.\s*getObject\(\))?\s*\.\s*(\w+)\(")
RE_REFERENCIA = re.compile(r"(?<![.\w])(?:this\s*\.\s*)?([a-z]\w*)\s*::\s*([a-z]\w*)")
RE_NUEVO = re.compile(r"new (?:[a-z_]\w*\.)*([A-Z]\w*)\(")
RETIRADA = ("OperacionRetirada", "410")
RE_COMENTARIO = re.compile(r"/\*.*?\*/|(?<!:)//[^\n]*", re.S)


def sin_comentarios(texto: str) -> str:
    return RE_COMENTARIO.sub(" ", texto)


def campos(texto: str, conocidos: dict[str, str] | None = None) -> dict[str, str]:
    """Nombre de variable -> tipo simple, de lo que el archivo declara (campos, parametros y locales)."""
    texto = RE_PROVEEDOR.sub(r"\1", texto)
    tipos = (conocidos or {}) | {n: t.rsplit(".", 1)[-1] for t, n in RE_CAMPO.findall(texto)} | dict(RE_VAR.findall(texto))
    # `var caso = proveedor.getIfAvailable();`: el tipo es el del proveedor.
    return tipos | {v: tipos[o] for v, o in RE_OPCIONAL.findall(texto) if o in tipos}


def cerrar(texto: str, desde: int, abre: str, cierra: str) -> int:
    nivel, i = 0, desde
    while i < len(texto):
        nivel += (texto[i] == abre) - (texto[i] == cierra)
        i += 1
        if nivel == 0:
            break
    return i


def llamadas(texto: str, tipos: dict[str, str]) -> set[tuple[str, str]]:
    """(tipo, metodo) de cada `variable.metodo(` o `variable::metodo` con tipo conocido y de cada `new Tipo(...).metodo(`."""
    salida = {(tipos[v], m) for v, m in RE_LLAMADA.findall(texto) + RE_REFERENCIA.findall(texto) if v in tipos}
    for n in RE_NUEVO.finditer(texto):
        m = re.match(r"\s*\.\s*(\w+)\(", texto[cerrar(texto, n.end() - 1, "(", ")"):])
        if m:
            salida.add((n.group(1), m.group(1)))
    return salida


def llamadas_a_fabrica(texto: str, fabricas: dict[str, str]) -> set[tuple[str, str]]:
    """`consulta().ejecutar(` y `conReloj(x).vigente(`: el tipo es el que devuelve ese metodo de la prueba."""
    salida = set()
    for n in RE_LLAMADA_A_FABRICA.finditer(texto):
        if n.group(1) in fabricas:
            m = re.match(r"\s*\.\s*(\w+)\(", texto[cerrar(texto, n.end() - 1, "(", ")"):])
            if m:
                salida.add((fabricas[n.group(1)], m.group(1)))
    return salida


def clases_del_servicio(raiz: pathlib.Path, servicio: str) -> set[str]:
    """Las clases con comportamiento. Un `record`, un `enum` o un tipo de `dominio` son datos: leerles un campo en una prueba
    no prueba la operacion."""
    return {p.stem for p in (raiz / "servicios" / servicio / "src" / "main" / "java").rglob("*.java")
            if "dominio" not in p.parts
            and not re.search(r"^(?:public )?(?:record|enum) " + p.stem + r"\b", p.read_text(encoding="utf-8"), re.M)}


RE_METODO = re.compile(
    r"\b(?:public|private|protected|static|final|default)\s+[^;={}()]*?\b(\w+)\s*\([^{};]*\)\s*(?:throws [\w., ]+)?\{"
    r"|(?<=\n)    (?:<[^>]+> )?(?:[a-z]\w*\.)*[A-Z][\w<>., ?\[\]]* (\w+)\([^{};]*\)\s*\{|(?<=\n)    void (\w+)\([^{};]*\)\s*\{")


def operaciones(raiz: pathlib.Path, servicio: str) -> dict[str, set[tuple[str, str]]]:
    """operationId -> (tipo del servicio, metodo) que invoca, siguiendo los metodos y clases de la capa web."""
    propias = clases_del_servicio(raiz, servicio)
    web: dict[str, tuple[dict[str, str], dict[str, str]]] = {}
    for p in (raiz / "servicios" / servicio / "src" / "main" / "java").rglob("web/**/*.java"):
        texto = sin_comentarios(p.read_text(encoding="utf-8"))
        cuerpos: dict[str, str] = {}
        for m in RE_METODO.finditer(texto):
            nombre = m.group(1) or m.group(2) or m.group(3)
            cuerpos[nombre] = cuerpos.get(nombre, "") + texto[m.end() - 1:cerrar(texto, m.end() - 1, "{", "}")]
        # Una variable local no le cambia el tipo al campo que se llama igual: sus tipos valen solo en su metodo.
        fuera = texto
        for cuerpo in cuerpos.values():
            fuera = fuera.replace(cuerpo, "{}")
        web[p.stem] = (campos(fuera), cuerpos)

    def alcanza(clase: str, metodo: str, vistos: set[tuple[str, str]]) -> set[tuple[str, str]]:
        if (clase, metodo) in vistos or clase not in web or metodo not in web[clase][1]:
            return set()
        vistos.add((clase, metodo))
        tipos, cuerpos = web[clase]
        cuerpo = cuerpos[metodo]
        tipos = campos(cuerpo, tipos)
        # Una operacion retirada responde 410 sin tocar la base: no hay permiso que probar.
        salida = {RETIRADA} if "OperacionRetirada(" in cuerpo else set()
        for otro in cuerpos:
            if re.search(r"(?<![.\w])" + otro + r"\(", cuerpo):
                salida |= alcanza(clase, otro, vistos)
        for t, m in llamadas(cuerpo, tipos):
            if t in web:
                salida |= alcanza(t, m, vistos)
            elif t in propias:
                salida.add((t, m))
        for t, m in RE_ESTATICA.findall(cuerpo):
            salida |= alcanza(t, m, vistos)
        return salida

    resultado: dict[str, set[tuple[str, str]]] = {}
    for clase, (_, cuerpos) in web.items():
        for nombre in cuerpos:
            resultado.setdefault(nombre, set()).update(alcanza(clase, nombre, set()))
    return resultado


def pruebas_con_rol(raiz: pathlib.Path, servicio: str) -> tuple[set[tuple[str, str]], set[tuple[str, str]], list[str]]:
    """Lo que llaman las pruebas con rol real, las rutas que piden, y los archivos que abren su propia conexion."""
    base = raiz / "servicios" / servicio / "src" / "test" / "java"
    textos = {p.stem: sin_comentarios(p.read_text(encoding="utf-8")) for p in base.rglob("*.java")}
    padre = {k: (m.group(2) if (m := RE_CLASE.search(t)) else None) for k, t in textos.items()}

    def linaje(k: str | None) -> list[str]:
        cadena: list[str] = []
        while k in textos and k not in cadena:
            cadena.append(k)
            k = padre[k]
        return cadena

    llamados: set[tuple[str, str]] = set()
    rutas: set[tuple[str, str]] = set()
    for k in textos:
        cadena = linaje(k)
        if not any(RE_ROL.search(textos[c]) for c in cadena):
            continue
        tipos: dict[str, str] = {}
        for c in reversed(cadena):
            tipos.update(campos(textos[c]))
        # `var cu = cu(doble)`: el tipo es el que devuelve ese metodo de la propia prueba o de su base.
        fabricas = {n: t for c in reversed(cadena) for t, n in RE_FABRICA.findall(textos[c])}
        tipos.update({v: fabricas[m] for v, m in RE_VAR_DE_METODO.findall(textos[k]) if m in fabricas})
        llamados |= llamadas(textos[k], tipos) | llamadas_a_fabrica(textos[k], fabricas)
        if "MockMvc" in "".join(textos[c] for c in cadena):
            rutas |= rutas_pedidas("\n".join(RE_CONSTANTE.findall(textos[k])) + "\n" + textos[k])
    sueltas = sorted(k for k, t in textos.items() if RE_CONEXION.search(t) or RE_DUENO_AL_CODIGO.search(t))
    return llamados, rutas, sueltas


def medir(raiz: pathlib.Path, endpoints) -> dict[str, dict]:
    salida: dict[str, dict] = {}
    for servicio in sorted({e.servicio for e in endpoints}):
        ops = operaciones(raiz, servicio)
        llamados, rutas, sueltas = pruebas_con_rol(raiz, servicio)
        huecos, total = [], 0
        for e in (x for x in endpoints if x.servicio == servicio):
            total += 1
            por_http = (e.metodo.lower(), normalizar_ruta(e.ruta)) in rutas
            if not por_http and not (ops.get(e.operation_id, set()) & (llamados | {RETIRADA})):
                huecos.append(e.operation_id)
        salida[servicio] = {"total": total, "operaciones": sorted(huecos), "conexiones": sueltas}
    return salida


def comparar(medido: dict[str, dict], tope: dict[str, dict]) -> list[str]:
    mal = []
    for s, v in medido.items():
        t = tope.get(s, {"operaciones": [], "conexiones": []})
        for op in sorted(set(v["operaciones"]) - set(t["operaciones"])):
            mal.append(f"{s}: la operacion `{op}` no tiene prueba con el rol real. Probala desde una base que conecte con"
                       f" ComoElServicio.conRol(\"svc_{s.replace('-', '_')}\"): la propia anda y la ajena se rechaza (ADR-093).")
        for c in sorted(set(v["conexiones"]) - set(t["conexiones"])):
            mal.append(f"{s}: `{c}` abre su propia conexion a la base o le da al codigo la del dueno. Usa"
                       f" ComoElServicio.conRol(...) para el codigo y ComoElServicio.dueno() para las fixturas (ADR-093).")
    return mal


def self_test() -> int:
    from collections import namedtuple
    E = namedtuple("E", "servicio metodo ruta operation_id")
    with tempfile.TemporaryDirectory() as d:
        raiz = pathlib.Path(d)
        web = raiz / "servicios/x/src/main/java/web"
        pru = raiz / "servicios/x/src/test/java"
        web.mkdir(parents=True)
        pru.mkdir(parents=True)
        (web.parent / "CU1Pagar.java").write_text("class CU1Pagar {}")
        (web / "PagosController.java").write_text(
            "class PagosController {\n private final CU1Pagar cu1;\n"
            " public Object pagar(UUID id) { return interno(id); }\n"
            " private Object interno(UUID id) { return cu1.pagar(id); }\n"
            " public Object anular(UUID id) { return cu1.anular(id); }\n"
            " public Object ver(UUID id) { return cu1.ver(id); }\n"
            " public Object listar() { return Vista.de(cu1); }\n"
            " public Object cerrar() { return Vista.cierre(cu1); }\n"
            " public Object pausar(UUID id) { return sobre(id, cu1::pausar); }\n"
            " public Object reanudar(UUID id) { return sobre(id, cu1::reanudar); }\n"
            " public Object otro() { Vista cu1 = null; return cu1; }\n}\n")
        (web / "Vista.java").write_text(
            "class Vista {\n    static bo.x.Modelo de(CU1Pagar cu1) { return cu1.listar(); }\n"
            "    static bo.x.Modelo cierre(CU1Pagar cu1) { return cu1.cerrar(); }\n}\n")
        (pru / "BaseReal.java").write_text(
            'abstract class BaseReal { static CU1Pagar pagoCU; void a() { ComoElServicio.conRol("svc_x"); } }')
        (pru / "BaseDueno.java").write_text(
            "abstract class BaseDueno { static CU1Pagar pagoCU; void a() { new DriverManagerDataSource(u); } }")
        (pru / "PagarTest.java").write_text("class PagarTest extends BaseReal { void t() { pagoCU.pagar(id); } }")
        (pru / "AnularTest.java").write_text(
            "class AnularTest extends BaseDueno { /* SET ROLE svc_x */ void t() { pagoCU.anular(id); } }")
        (pru / "ListarTest.java").write_text(
            "class ListarTest extends BaseReal { CU1Pagar armar(String s) { return null; } CU1Pagar otra() { return null; }"
            " void t() { armar(f(1)).listar(); otra(); } }")
        (pru / "CerrarTest.java").write_text(
            "class CerrarTest extends BaseDueno { CU1Pagar armar() { return null; } void t() { armar().cerrar(); } }")
        (pru / "PausarTest.java").write_text("class PausarTest extends BaseReal { void t() { pagoCU.pausar(id); } }")
        eps = [E("x", "POST", "/p/{id}/pausa", "pausar"), E("x", "DELETE", "/p/{id}/pausa", "reanudar")]
        eps += [E("x", "GET", "/p", "listar"), E("x", "POST", "/c", "cerrar"), E("x", "POST", "/p/{id}", "pagar"), E("x", "DELETE", "/p/{id}", "anular"), E("x", "GET", "/p/{id}", "ver")]
        m = medir(raiz, eps)["x"]
        casos = [
            ("pagar" not in m["operaciones"], "correcto: probada con rol real, aunque la variable se llame distinto"),
            ("anular" in m["operaciones"], "limite: probada solo como dueno no cuenta, aunque un comentario nombre el rol"),
            ("ver" in m["operaciones"], "invalido: sin ninguna prueba"),
            (m["conexiones"] == ["BaseDueno"], "conexion propia detectada"),
            ("listar" not in m["operaciones"], "correcto: la prueba arma el caso de uso en un metodo, y el controlador delega"),
            ("cerrar" in m["operaciones"], "invalido: el mismo patron probado como dueno no cuenta"),
            ("pausar" not in m["operaciones"], "correcto: el controlador pasa el metodo por referencia (`cu1::pausar`)"),
            ("reanudar" in m["operaciones"], "invalido: por referencia y sin prueba tampoco cuenta"),
            (len(comparar({"x": m}, {})) == 5, "sin tope, todo hueco falla"),
            (not comparar({"x": m}, {"x": m}), "igual al tope no falla"),
        ]
        for ok, nombre in casos:
            print(("PASS " if ok else "FAIL ") + nombre)
        return 0 if all(ok for ok, _ in casos) else 1


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--huecos", action="store_true")
    ap.add_argument("--bajar-tope", action="store_true")
    ap.add_argument("--self-test", action="store_true")
    a = ap.parse_args()
    if a.self_test:
        return self_test()
    medido = medir(RAIZ, relevar()[0])
    tope = json.loads(TOPE.read_text(encoding="utf-8")) if TOPE.exists() else None
    if a.bajar_tope:
        nuevo = {s: {k: sorted(set(v[k]) & set(tope[s][k])) if tope and s in tope else v[k]
                     for k in ("operaciones", "conexiones")} for s, v in medido.items()}
        TOPE.write_text(json.dumps(nuevo, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
        tope = nuevo
    for s, v in medido.items():
        print(f"{s:20} operaciones={v['total']:3} con_rol_real={v['total'] - len(v['operaciones']):3}"
              f" huecos={len(v['operaciones']):3} conexiones_sueltas={len(v['conexiones']):2}")
        if a.huecos and v["operaciones"]:
            print("    " + ", ".join(v["operaciones"]))
    total = sum(v["total"] for v in medido.values())
    huecos = sum(len(v["operaciones"]) for v in medido.values())
    print(f"TOTAL operaciones={total} con_rol_real={total - huecos} huecos={huecos}")
    mal = comparar(medido, tope or {})
    mal += [f"{s}: esta en el tope y no se encontro su contrato: no se miro" for s in tope or {} if s not in medido]
    for m in mal:
        print("FALLA", m)
    return 1 if mal else 0


if __name__ == "__main__":
    sys.exit(main())
