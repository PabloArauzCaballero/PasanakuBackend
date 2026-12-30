#!/usr/bin/env python3
"""TODA ruta HTTP que llaman la app Flutter, el backoffice, la web, el portal y sus paquetes existe, con ese método, en
algún `servicios/*/src/main/resources/openapi/*.yaml`.

Uso:  python3 scripts/verificar_rutas_llamadas.py [raíz] [--detalle]     (solo lee archivos; sale 1 si falla)

Cómo: (1) evalúa la URL de cada `dio.get(..)`, `http.post(..)`, `httpResource(..)`, `fetch(..)` resolviendo constantes,
funciones, parámetros de ayudantes y plantillas (`${x}`/`$x` -> {x}; `gateway` -> ''); (2) barre los literales TS que
empiezan en el gateway (método «?» = cualquiera); (3) lo invocado en `DefaultApi`/`DefaultService` es un operationId del
contrato. Lo que no se resuelve ES una falla, salvo `RESUELTAS_A_MANO`. No detecta: consulta, cuerpos, cabeceras ni roles;
URL que llegan del servidor; ayudantes cuyo receptor no se llame dio/http; `href`/`src` sin `gateway`; modelos generados
viejos. Ante definiciones homónimas elige la anterior más cercana, sin mirar el ámbito real.
"""
import pathlib
import re
import sys
R = pathlib.Path(next((a for a in sys.argv[1:] if not a.startswith("--")), pathlib.Path(__file__).resolve().parent.parent)).resolve()
RAICES = ["apps/movil/lib", "apps/backoffice/src", "apps/web/src", "apps/portal-socios/src"] + [
    f"packages/{p.name}/{d}" for p in sorted((R / "packages").glob("*")) for d in ("src", "lib") if (p / d).is_dir()]
EXCLUIR = re.compile(r"(\.(spec|test|pruebas|apoyo|d)\.ts|\.(g|freezed)\.dart)$|/(node_modules|generado|generated|test|pruebas|e2e)/")

# --- Excepciones legítimas (explícitas): sin contrato, externas/estáticas y expresiones resueltas a mano ---
SIN_CONTRATO_LEGITIMAS = {  # "MÉTODO /ruta": por qué
    "HEAD /index.html": "archivo estático de la propia app (detector de versión nueva), no es la API",
    "GET /version": "la sirve el borde (ruta propia del gateway, scripts/generar_gateway.py), no un caso de uso",
}
NO_ES_API = re.compile(r"^(https?:|wss?:|data:|blob:|assets?/|/assets/|\./|\.\./)")  # URL externas y archivos estáticos
RESUELTAS_A_MANO = {  # (archivo, trozo de la expresión) -> rutas posibles (enums del cliente); [] = no hay ruta nueva
    ("dominio/pago_igual_reciente.dart", "${acto.recurso}"): ["GET /billetera/{x}/movimientos", "GET /billetera/{x}/retiros"],
    ("cuenta_suspendida/dominio/responder_la_medida.dart", "${pedido.tipo.name}"): [
        "POST /identidad/medidas-cuenta/{x}/descargo", "POST /identidad/medidas-cuenta/{x}/apelacion"],
    ("expediente/dominio/responder_el_caso.dart", "${pedido.tipo.ruta}"): [
        "POST /incumplimientos/{x}/descargo", "POST /incumplimientos/{x}/descargo/apelacion"],
    ("acceso/dominio/cuenta.ts", "${decision}"): ["POST /cuenta/recuperaciones/{x}/aprobacion", "POST /cuenta/recuperaciones/{x}/rechazo"],
    ("movil/lib/dominio/cliente.dart", "opciones"): [],  # reintento de una petición ya hecha
    ("web/src/server.ts", "req.originalUrl"): [],  # proxy SSR: reenvía lo que pide el navegador
    ("portal-socios/src/app/nucleo/mas-por-cursor.ts", "destino"): [],  # página siguiente de una URL ya contada
}
GATEWAY = re.compile(r"^(this\.)?(gateway|gw|GW|baseDelGateway|inject\(GATEWAY\))(\(\))?$")
X = "{x}"

def contrato():
    rutas, operaciones = [], {}
    for y in sorted(R.glob("servicios/*/src/main/resources/openapi/*.yaml")):
        en_paths, ruta = False, None; ids = operaciones.setdefault(y.stem, set())
        for linea in y.read_text(encoding="utf-8").splitlines():
            if re.match(r"^\S", linea) and not linea.startswith("#"):
                en_paths = linea.startswith("paths:")
            if m := re.match(r"\s+operationId:\s*(\w+)", linea): ids.add(ultimo := m[1])
            if m := re.match(r"\s+x-cliente-dart:\s*([\w-]+)", linea):  # viaja en el cliente Dart de otro servicio
                operaciones.setdefault("dart:" + m.group(1), set()).add(ultimo)
            if en_paths and (m := re.match(r"^  [\"']?(/[^\"':]*)[\"']?:", linea)): ruta = m.group(1)
            if en_paths and ruta and (m := re.match(r"^    (get|post|put|patch|delete):", linea)): rutas.append((m.group(1).upper(), ruta))
    return rutas, operaciones

def sin_comentarios(t: str) -> str:
    patron = r"""('(?:\\.|[^'\\\n])*'|"(?:\\.|[^"\\\n])*"|`(?:\\.|[^`\\])*`)|(/\*.*?\*/|//[^\n]*)"""
    return re.sub(patron, lambda m: m.group(1) or re.sub(r"[^\n]", " ", m.group(2)), t, flags=re.S)

def cortar(t: str, i: int, fin: str = ",);\n") -> tuple[str, int]:
    """La expresión que empieza en `i`, hasta el primer terminador a profundidad cero."""
    j, hondo = i, 0
    while j < len(t):
        c = t[j]
        if c in "'\"`":
            k = j + 1
            while k < len(t) and t[k] != c:
                k += 2 if t[k] == "\\" else 1
            j = k + 1
            continue
        if c in ")]}" and not hondo: break
        if c in "([{)]}":
            hondo += 1 if c in "([{" else -1
        elif not hondo and c in fin and not (c == "\n" and (not t[i:j].strip() or re.match(r"\s*[?:+.'\"`]", t[j:]))):
            break
        j += 1
    return t[i:j].strip(), j

def partir(e: str, sep: str) -> list[str]:
    partes, i = [], 0
    while True:  # cortes a profundidad cero
        p, j = cortar(e, i, sep); partes.append(p)
        if j >= len(e): return partes
        i = j + 1

class Fuente:
    def __init__(self, p: pathlib.Path):
        self.p, self.rel = p, p.relative_to(R).as_posix(); self.t = sin_comentarios(p.read_text(encoding="utf-8"))
        self.dart = p.suffix == ".dart"
        self.defs: dict[str, list[tuple[int, list[str], str]]] = {}
        t = self.t
        for m in re.finditer(r"\b(?:const|final|let|var|readonly|String|get)\s+(?:String\??\s+)?([\w$]+)(?:\s*:\s*[\w<>\[\] |]+?)?\s*(?:=>|=(?!=))\s*", t):
            self._def(m.group(1), m.end())
        for m in re.finditer(r"\b(?:private|protected|static)\s+([\w$]+)\s*=(?!=)\s*", t):
            self._def(m.group(1), m.end())
        self.funciones: list[tuple[int, str, list[str], str]] = []
        for m in re.finditer(r"\b(?:function|const|let|private|protected|readonly|String)\s+(?:get\s+)?([\w$]+)\s*(?:<[^<>()]*>)?\s*(?:=\s*)?(?:async\s*)?(?:<[^<>()]*>)?\(", t):
            crudos, j = cortar(t, m.end(), "")
            if not (c := re.compile(r"\)\s*(?::\s*(?:\([^()]*\)\s*=>\s*)?[\w<>\[\]| ,.]+?)?\s*(=>|\{)\s*").match(t, j)): continue
            params = [a.strip() for a in partir(re.sub(r"<[^()]*?>", "", crudos).strip("{} \n"), ",") if a.strip()]
            i = c.start(1) if c.group(1) == "{" else c.end(); self.funciones.append((m.start(), m.group(1), params, i))
            if c.group(1) != "{": self._def(m.group(1), i, params)
            else: self.defs.setdefault(m.group(1), []).append((i, params, "{" + cortar(t, i + 1, "")[0] + "}"))
    def _def(self, nombre: str, i: int, params: list[str] | None = None):
        e = cortar(self.t, i, ";\n" if not self.dart else ";")[0].rstrip(";")
        if m := re.match(r"^(?:computed|signal)\(\s*\(\)\s*=>\s*(.*)\)$", e, re.S): e = m.group(1)
        self.defs.setdefault(nombre, []).append((i, params or [], e))
GLOBALES, FUENTES = {}, []  # definiciones por nombre y archivos leídos

def evaluar(f: Fuente, e: str, pos: int, amb: dict, hondo: int = 0) -> list[str] | None:
    """Valores posibles de una expresión de URL, o None si no se sabe."""
    e = re.sub(r"^(await\s+|return\s+)+|(\s+as\s+[\w<>]+|!)+$", "", e.strip())
    if hondo > 8 or not e: return None
    sub = lambda x, fu=f, am=amb, po=pos: evaluar(fu, x, po, am, hondo + 1)
    if e in ("undefined", "null"): return []  # la rama sin petición
    if m := re.match(r"^\{\s*url:\s*", e):  # { url, params } de httpResource
        return sub(cortar(e, m.end(), ",}")[0])
    if e.startswith("{"):  # cuerpo de bloque: la unión de sus `return`
        ini = max(f.t.find(e[1:-1].strip()[:60], max(pos - 5, 0)), pos); total = []
        for m in re.finditer(r"\breturn\s+", e):
            x = cortar(e, m.end(), ";\n}")[0]; v = sub(x, po=ini + m.start())
            if v is None: return None
            total += v
        return total or None
    if m := re.match(r"^([A-Z_]+)\[[^\]]+\](\(.*\))?$", e):  # tabla de rutas: todas sus entradas
        tabla = cortar(f.t, f.t.find("{", f.t.find(f"const {m.group(1)}")) + 1, "")[0]
        v = [u for x in re.findall(r"(?:=>|:)\s*(`[^`]*`|'/[^']*')", tabla) for u in sub(x) or []]
        return v or None
    if len(o := partir(e, "?")) == 3 and not o[1]:  # a ?? b
        return sub(o[0]) if o[2] in ("''", '""') else None
    if GATEWAY.match(e) or e.endswith("options.baseUrl"): return [""]
    if e.startswith("(") and cortar(e, 1, "")[1] == len(e) - 1: return sub(e[1:-1])
    q = partir(e, "?")
    if len(q) == 2 and len(r := partir(q[1], ":")) == 2:
        a, b = sub(r[0]), sub(r[1])
        return None if a is None or b is None else a + b
    if len(mas := partir(e, "+")) > 1:
        total = [""]
        for n, parte in enumerate(mas):  # concatenación
            v = sub(parte)
            if v is None and n == 0: return None
            total = [a + b for a in total for b in (v if v is not None else [X])]
        return total
    if e[0] in "'\"`":
        total, i = [""], 0
        while i < len(e) and e[i] in "'\"`":  # literales pegados (Dart)
            com, i = e[i], i + 1
            while i < len(e) and e[i] != com:
                interior = None
                if e.startswith("${", i):
                    interior, j = cortar(e, i + 2, ""); i = j + 1
                elif f.dart and (m := re.compile(r"\$([A-Za-z_]\w*)").match(e, i)):
                    interior, i = m.group(1), m.end()
                if interior is None:
                    total, i = [a + e[i] for a in total], i + 1
                    continue
                v = sub(interior)
                if v is None and total == [""]: return None  # prefijo desconocido: no se adivina
                total = [a + b for a in total for b in (v if v is not None and all(s == "" or "/" in s for s in v) else v if v and len(v) > 1 else [X])]
            i += 1
            i = len(e) - len(e[i:].lstrip())
        return total
    if m := re.match(r"^(?:[\w$]+(?:\??\.))*?([\w$]+)(\(.*\))?$", e, re.S):
        nombre, args = m.group(1), m.group(2)
        if nombre in ("encodeURIComponent", "encodeComponent", "encodeURI"): return [X]
        if args is None and nombre in amb: return amb[nombre]
        # una definición del archivo (la anterior más cercana); si no, la única de ese nombre en otro archivo
        propias, otra = f.defs.get(nombre), None
        for imp in re.finditer(r"import\s*(?:type\s*)?\{([^}]*)\}\s*from\s*'(\.[^']*)'", f.t):
            if not propias and nombre in re.findall(r"[\w$]+", imp.group(1)):
                destino = (f.p.parent / (imp.group(2) + ".ts")).resolve()
                otra = next((x for x in FUENTES if x.p == destino and nombre in x.defs), None)
        if otra: fu, d = otra, otra.defs[nombre][-1]
        elif propias: fu, d = f, ([d for d in propias if d[0] <= pos] or propias)[-1]
        elif len(g := GLOBALES.get(nombre, [])) >= 1 and len({x[1][2] for x in g}) == 1: fu, d = g[0]
        else:
            if "." in e and args is None:  # propiedad de un objeto: todos sus valores literales en el archivo
                v = [u for x in re.findall(rf"\b{nombre}:\s*('/[^']*')", f.t) for u in sub(x) or []]
                if v: return v
            return de_parametro(f, nombre, pos, hondo)
        dpos, params, cuerpo = d
        if cuerpo.strip() == e: return None
        if (m := re.match(r"^crearUrlDelSocio\((.*)\)$", cuerpo)) and args:  # constructor del portal
            base = m.group(1).strip("'") or "socios"; v = sub(partir(args[1:-1], ",")[0] or "''")
            return None if v is None else [f"/{base}/{X}{s}" for s in v]
        amb2 = {}; pasados = partir(args[1:-1], ",") if args and args != "()" else []
        for n, p in enumerate(params):
            nom, _, defecto = p.partition("="); nom = nom.split(":")[0].split()[-1].rstrip("?")
            v = sub(pasados[n]) if n < len(pasados) else evaluar(fu, defecto, dpos, {}, hondo + 1) if defecto else None
            amb2[nom] = v if v is not None else [X]
        return evaluar(fu, cuerpo, dpos, amb2, hondo + 1)
    return None

def de_parametro(f: Fuente, nombre: str, pos: int, hondo: int) -> list[str] | None:
    """`nombre` es un parámetro de un ayudante: la unión de lo que le pasan quienes lo llaman."""
    nom = lambda p: p.partition("=")[0].split(":")[0].split()[-1].rstrip("?") if p.partition("=")[0].split(":")[0].split() else ""
    previas = [x for x in f.funciones if x[0] <= pos and nombre in map(nom, x[2])]
    if not previas: return None
    ini, fn, params, _ = previas[-1]; n = list(map(nom, params)).index(nombre)
    llamada = re.compile(rf"(?<![\w$.])(?<!function ){fn}\s*(?:<(?:[^<>()]|<[^<>()]*>)*>)?\(")
    propias = [(f, m) for m in llamada.finditer(f.t) if not f.t[:m.start()].endswith(("const ", "String "))]; total = []
    for fu, m in propias or [(fu, m) for fu in FUENTES if fu.dart == f.dart and f"/{f.p.stem}'" in fu.t for m in llamada.finditer(fu.t)]:
        pasados = partir(cortar(fu.t, m.end(), "")[0], ",")
        if n < len(pasados) and ":" not in pasados[n][:20]:
            v = evaluar(fu, pasados[n], m.start(), {}, hondo + 1)
            if v is None: return None
            total += v
    return total or None

def normalizar(u: str) -> str:
    u = u.split("?")[0].split("#")[0]
    u = re.sub(r"(?<=[^/])\{x\}", "", u)  # sufijo pegado a un segmento: es la cadena de consulta
    return u.rstrip("/") or "/"

def existe(rutas, metodo: str, ruta: str) -> bool:
    s = ruta.split("/")
    sirve = lambda pedido, t: pedido == t or (t.startswith("{") and not (re.search(r"[Ii]d\}$", t) and re.fullmatch(r"[a-z-]+", pedido)))  # `mia` no es `{expedienteId}`
    return any(metodo in (m, "?") and len(s) == len(t) and all(map(sirve, s, t))
               for m, t in ((m, c.split("/")) for m, c in rutas))

def saltar_genericos(t: str, i: int) -> int:
    if i < len(t) and t[i] == "<":
        n = 0
        while i < len(t):
            n += (t[i] == "<") - (t[i] == ">" and t[i - 1] != "="); i += 1
            if not n: break
    return i
HTTPISH = re.compile(r"(dio|http)(Provider)?\)?(\(\))?\s*\??$", re.I)
LLAMADA = re.compile(r"(?:(?<=\.)(get|post|put|patch|delete|head|getUri|download)\b|\b(httpResource|fetch|EventSource)\b)")

def principal() -> int:
    rutas, operaciones = contrato()
    fuentes = [Fuente(p) for d in RAICES for p in sorted((R / d).rglob("*")) if p.suffix in (".ts", ".dart") and not EXCLUIR.search(p.as_posix())]
    FUENTES.extend(fuentes)
    for f, nombre, ds in ((f, *par) for f in fuentes for par in f.defs.items()): GLOBALES.setdefault(nombre, []).extend((f, d) for d in ds)
    usos: dict[tuple[str, str], list[str]] = {}
    irresueltas, generadas, vistas_a_mano = [], [], set()
    def anotar(metodo, url, f, pos) -> bool:
        if NO_ES_API.match(url) or not url.startswith("/"): return False
        usos.setdefault((metodo, normalizar(url)), []).append(f"{f.rel}:{f.t.count(chr(10), 0, pos) + 1}")
        return True
    for f, t in ((f, f.t) for f in fuentes):
        for m in LLAMADA.finditer(t):
            verbo, libre = m.group(1), m.group(2); i = saltar_genericos(t, m.end())
            if i >= len(t) or t[i] != "(": continue
            receptor = t[max(0, m.start() - 60):m.start() - 1].rstrip() if verbo else ""
            es_http = bool(libre) or bool(HTTPISH.search(receptor)); expr = cortar(t, i + 1, ",")[0]
            metodo = (verbo or "get").upper().replace("GETURI", "GET").replace("DOWNLOAD", "GET")
            if libre:
                expr = re.sub(r"^\(\)\s*=>\s*", "", expr)
                if expr.startswith("{") or expr.startswith("({"):
                    if mm := re.search(r"method:\s*'(\w+)'", expr): metodo = mm.group(1).upper()
                    k = re.search(r"url:\s*", expr); expr = cortar(expr, k.end(), ",}")[0] if k else expr
                if libre == "fetch" and (mm := re.search(r"method:\s*'(\w+)'", cortar(t, i + 1, "")[0])): metodo = mm.group(1).upper()
            valores = evaluar(f, expr, m.start(), {}); linea = t.count("\n", 0, m.start()) + 1
            clave = next((k for k in RESUELTAS_A_MANO if f.rel.endswith(k[0]) and k[1] in expr), None)
            if clave:
                vistas_a_mano.add(clave)
                for declarada in RESUELTAS_A_MANO[clave]: anotar(*declarada.split(" ", 1), f, m.start())
            elif valores is None:
                if es_http and expr: irresueltas.append(f"{metodo} {expr!r}  {f.rel}:{linea}")
            else:
                for v in valores:
                    if es_http or (v.startswith("/") and "${" in expr):
                        if not anotar(metodo, v, f, m.start()) and not NO_ES_API.match(v):  # una llamada http cuya ruta no se entiende no se calla
                            irresueltas.append(f"{metodo} {expr!r} -> {v!r}  {f.rel}:{linea}")
        if not f.dart:  # barrido: literales que arrancan en el gateway, aunque no estén en una llamada reconocida
            for m in re.finditer(r"`\$\{(?:this\.)?(?:gateway|gw|GW|base|inject\(GATEWAY\))(?:\(\))?\}", t):
                for v in evaluar(f, cortar(t, m.start(), ",);\n")[0], m.start(), {}) or []:
                    u = normalizar(v); linea = f"{f.rel}:{t.count(chr(10), 0, m.start()) + 1}"
                    ya = any(linea in d or u == r for (_, r), d in usos.items())
                    es_base = any(c.startswith(u.split("/{x}")[0] + "/") for _, c in rutas)  # prefijo de otras rutas
                    if not ya and not es_base: anotar("?", v, f, m.start())
        # clientes generados: el método invocado es un operationId del contrato importado
        servicios = [s.replace("nucleofinanciero", "nucleo-financiero") for s in
                     re.findall(r"package:aportaya_cliente_(\w+)/|clientes/angular/([\w-]+)/api/default", t) for s in s if s]
        if servicios and (f.dart or "DefaultService" in t):
            ids = set().union(*(operaciones.get(k, set()) for s in servicios for k in (s, "dart:" + s if f.dart else s)))
            nombres = re.findall(r"\b(_?\w+)\s*(?:=>?)\s*(?:new\s+)?(?:\w+\.)?Default(?:Api|Service)\(", t)
            nombres += re.findall(r"\bDefault(?:Api|Service)\s+(?:get\s+)?(_?\w+)", t)
            patron = r"Default(?:Api|Service)\((?:[^()]|\((?:[^()]|\([^()]*\))*\))*\)\s*\.\s*(\w+)\("
            if nombres: patron += r"|(?<![\w.])(?:this\.)?(?:%s)\s*\.\s*(\w+)\(" % "|".join(set(nombres))
            for m in re.finditer(patron, t):
                op = next(g for g in m.groups() if g)
                generadas.append((op, op in ids, f"{f.rel}:{t.count(chr(10), 0, m.start()) + 1}", servicios))
    usadas_exc = [f"{m} {r}" for m, r in usos if f"{m} {r}" in SIN_CONTRATO_LEGITIMAS]
    faltan = [(m, r, d) for (m, r), d in sorted(usos.items(), key=lambda kv: (kv[0][1], kv[0][0]))
              if f"{m} {r}" not in SIN_CONTRATO_LEGITIMAS and not existe(rutas, m, r)]
    podridas = [k for k in RESUELTAS_A_MANO if k not in vistas_a_mano and any(f.rel.endswith(k[0]) for f in fuentes)]
    irresueltas += [f"(excepción que ya no calza con el código) {k}" for k in podridas]; sin_op = [g for g in generadas if not g[1]]
    print(f"contrato: {len(rutas)} operaciones · fuentes: {len(fuentes)} · rutas (método+ruta) llamadas: {len(usos)} "
          f"· usos: {sum(map(len, usos.values()))} · llamadas a clientes generados: {len(generadas)}")
    print(f"faltan: {len(faltan)} · operationId inexistentes: {len(sin_op)} · sin resolver: {len(irresueltas)} · excepciones: {usadas_exc}")
    lineas = [f"FALTA {m} {r}  {', '.join(sorted(set(d)))}" for m, r, d in faltan]
    lineas += [f"FALTA operationId {op} en {serv}  {donde}" for op, _, donde, serv in sin_op]
    lineas += [f"SIN RESOLVER {x}" for x in irresueltas]
    if "--detalle" in sys.argv: lineas += [f"uso {m} {r}  {d[0]}" for (m, r), d in sorted(usos.items(), key=lambda kv: kv[0][1])]
    print("".join(f"  {x}\n" for x in lineas), end="")
    return 1 if faltan or sin_op or irresueltas or not usos or not rutas else 0
if __name__ == "__main__": sys.exit(principal())
