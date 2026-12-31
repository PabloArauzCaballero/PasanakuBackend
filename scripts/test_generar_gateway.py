#!/usr/bin/env python3
"""
Pruebas del generador de la configuracion de Kong (ADR-060).

    python3 -I scripts/test_generar_gateway.py      (desde la raiz del repo)

Sin dobles: corren contra el modelo, los contratos OpenAPI y el codigo real de servicios/,
que es lo que la entrada publica tiene que reflejar. La validacion de Kong
(`kong config parse`) y el comportamiento (401/429/balanceo) se ejercitan aparte, contra
Kong de verdad (evidencia H3.S2.* y H3.S3.*).
"""

import json
import pathlib
import re
import shlex
import subprocess
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import yaml  # noqa: E402

import generar_gateway as gg  # noqa: E402
from modelo import PREFIJOS, REPLICAS_GATEWAY, RUTAS_SENSIBLES  # noqa: E402

AVISOS = {"aportes--publico--recibirwebhookpasarela", "nucleo-financiero--publico--recibiravisoderecarga"}


def _rutas(config):
    return {r["name"]: (s["name"], r) for s in config["services"] for r in s["routes"]}


def _plugins(route):
    return {p["name"]: p["config"] for p in route.get("plugins", [])}


def _camino_ejemplo(camino):
    return re.sub(r"\{[^}]+\}", "00000000-0000-4000-8000-000000000000", camino)


def _camino(route, url):
    """Lo que el regex de la route le deja al servicio, o None si no matchea."""
    for patron in route["paths"]:
        # Kong (PCRE/Rust) acepta `(?i)` despues de `~/`; el `re` de Python solo al principio: se pasa a flag.
        regex = patron[1:].replace("(?<camino>", "(?P<camino>")
        flags = re.IGNORECASE if "(?i)" in regex else 0
        m = re.match(regex.replace("(?i)", ""), url, flags)
        if m:
            return m.group("camino")
    return None


def _desplazar_32(valor, bits):
    """`bit.lshift(valor, bits)` de LuaJIT sobre un NUMERO: aritmetica de 32 bits (cuenta mod 32, resultado con signo)
    que despues `bit.bor` extiende con signo a 64 bits al combinarlo con un uint64."""
    x = (int(valor) << (bits & 31)) & 0xFFFFFFFF
    return (x - (1 << 32) if x & 0x80000000 else x) & 0xFFFFFFFFFFFFFFFF


def _prioridad_kong(route):
    """`get_priority` de Kong 3.9.1 para una route http del router `traditional_compatible` (el default):
    https://github.com/Kong/kong/blob/3.9.1/kong/router/transform.lua (igual byte a byte al de la imagen). Lo fija
    test_la_prioridad_modelada_es_la_de_kong_3_9_1 con valores sacados de la imagen. Como Kong, no admite regex y
    planos (o planos de distinto largo) en la misma route: el router los parte antes; el generador no los mezcla."""
    vacio = lambda v: not v  # noqa: E731  (None, [] o {}: is_empty_field)
    peso = sum(not vacio(route.get(k)) for k in ("sources", "destinations", "methods", "hosts"))
    cabeceras = len(route.get("headers") or {})
    peso += (cabeceras > 0) + (not vacio(route.get("snis"))) + (not vacio(route.get("paths")))
    hosts = route.get("hosts")
    solo_host_plano = isinstance(hosts, list) and not any("*" in h for h in hosts)
    caminos = route.get("paths") or []
    regex = bool(caminos) and caminos[0].startswith("~")
    if any(c.startswith("~") != regex or (not regex and len(c) != len(caminos[0])) for c in caminos):
        raise ValueError(f"route con paths de distinto grupo: {route.get('name')}")
    largo = 0 if regex or not caminos else len(caminos[0])
    return (_desplazar_32(peso, 61) | (1 << 60 if solo_host_plano else 0) | (1 << 51 if regex else 0)
            | _desplazar_32(min(cabeceras, 255), 52) | _desplazar_32(route.get("regex_priority", 0) if regex else 0, 19)
            | (largo & 0x7FFFF))


RAIZ = pathlib.Path(__file__).resolve().parent.parent
# H3.S2.M6, ronda 8 (REV-B7 punto 2): el inventario recorre TODO el repositorio (`git ls-files` con los no
# rastreados que git no ignora), no una lista de carpetas: un `Makefile` o un `compose.*.yaml` en la raiz entraban por
# el hueco. Solo se excluye, con razon: los registros de trabajo de `docs/trabajo/` en texto narrativo (.md/.txt/
# .patch/.tsv: cuentan los mutantes que el revisor ataco, no corren) y sus `evidencia/` (bancos que construyen
# mutantes A PROPOSITO). Un guion en `docs/trabajo/` fuera de `evidencia/` SI se lee. Esto es red barata: lo que
# decide es la guardia de arranque de la imagen (inyectar.lua, despliegue/kong/probar_guardia.sh).
_NARRATIVA_DE_TRABAJO = (".md", ".txt", ".patch", ".tsv")

# H3.S2.M6, ronda 7 (REV-B6): el inventario se arma por ESTRUCTURA, no por la forma del texto. Un comando de build es
# cualquier invocacion de un constructor de imagenes OCI cuyo subcomando efectivo construye, con lo que sea entre medio
# (opciones globales como `--context x`, `-H x`, `--config x`, `--log-level x`): `docker build`, `docker image build`,
# `docker buildx build`, `docker buildx bake`, `docker builder build`, `podman build`, `buildah bud`, `nerdctl build`.
_CONSTRUCTORES = {"docker", "podman", "nerdctl", "buildah"}
_SUBCOMANDOS_QUE_CONSTRUYEN = {"build", "bake", "bud"}
_SEPARADORES = {"&&", "||", ";", "|", "&", "(", ")", ";;"}


def _etiqueta(imagen):
    """`aportaya/kong:<x>` -> `<x>`; cualquier otra cosa (una variable, sin -t) se trata como produccion."""
    if not imagen:
        return "?"
    return imagen.split("aportaya/kong:", 1)[1] if "aportaya/kong:" in imagen else imagen


def _tokens(linea):
    lexer = shlex.shlex(linea, posix=True, punctuation_chars=True)
    lexer.whitespace_split = True
    lexer.commenters = ""
    try:
        return list(lexer)
    except ValueError:
        return [t.strip("\"'") for t in linea.split()]


def _segmentos(tokens):
    """Parte una linea de shell en comandos simples (`a && b; c | d`)."""
    segmento = []
    for t in tokens:
        if t in _SEPARADORES:
            if segmento:
                yield segmento
            segmento = []
        else:
            segmento.append(t)
    if segmento:
        yield segmento


def _es_build(segmento):
    """True si el comando simple invoca un constructor de imagenes que construye. Busca el ejecutable en cualquier
    posicion (`sudo docker`, `construir docker`, `CONFIG=x docker`, `/usr/bin/docker`) y despues el primer token que
    no sea una opcion ni su valor; si es `image`, `buildx` o `builder`, mira el siguiente. Fail-closed: si una opcion
    global desconocida se come el subcomando, igual se reconoce cualquier `build`/`bake`/`bud` suelto del comando."""
    for i, t in enumerate(segmento):
        if t.rsplit("/", 1)[-1] in _CONSTRUCTORES:
            resto = segmento[i + 1:]
            return any(r in _SUBCOMANDOS_QUE_CONSTRUYEN for r in resto)
    # Otros constructores (kaniko, img, ...): toda invocacion con `--build-arg` es una build.
    return any(t == "--build-arg" or t.startswith("--build-arg=") for t in segmento)


def _docker_build(tokens):
    """(etiquetas, CONFIG o None) de un comando de build, con cualquier orden y forma de las opciones
    (`--build-arg CONFIG=x`, `--build-arg=CONFIG=x`, `-t x`, `--tag x`, `--tag=x`, `-tx`, `--destination x`) y, en
    `bake`, `--set <target>.args.CONFIG=x` / `--set <target>.tags=x`."""
    config = None
    etiquetas = []
    i = 0
    while i < len(tokens):
        t, siguiente = tokens[i], tokens[i + 1] if i + 1 < len(tokens) else None
        valor_arg = None
        if t == "--build-arg" and siguiente is not None:
            valor_arg, i = siguiente, i + 1
        elif t.startswith("--build-arg="):
            valor_arg = t.split("=", 1)[1]
        elif t in ("-t", "--tag", "--destination") and siguiente is not None:
            etiquetas.append(siguiente)
            i += 1
        elif t.startswith(("--tag=", "--destination=")):
            etiquetas.append(t.split("=", 1)[1])
        elif t.startswith("-t") and not t.startswith("--") and len(t) > 2:
            etiquetas.append(t[2:])
        elif t == "--set" and siguiente is not None:
            clave, _, valor = siguiente.partition("=")
            if clave.endswith(".args.CONFIG"):
                valor_arg = "CONFIG=" + valor
            elif clave.endswith(".tags"):
                etiquetas.append(valor)
            i += 1
        if valor_arg is not None and valor_arg.startswith("CONFIG="):
            config = valor_arg.split("=", 1)[1]
        elif valor_arg == "CONFIG":
            # `--build-arg CONFIG` sin valor toma el del entorno: no se sabe cual es, nunca cuenta como produccion.
            config = "<del entorno>"
        i += 1
    return [_etiqueta(e) for e in etiquetas] or ["?"], config


def _config_de_args(args):
    if isinstance(args, dict):
        return args.get("CONFIG")
    if isinstance(args, list):
        return next((a.split("=", 1)[1] if "=" in a else "<del entorno>"
                     for a in args if isinstance(a, str) and a.split("=", 1)[0] == "CONFIG"), None)
    if isinstance(args, str):  # build-push-action: `build-args: |` con una `K=v` por linea (o separadas por coma)
        return _config_de_args([a.strip() for a in re.split(r"[\n,]", args) if a.strip()])
    return None


_KONG = (RAIZ / "despliegue/kong").resolve()
_BASE = [RAIZ]  # carpeta del archivo que se esta leyendo (compose resuelve `context` relativo a ella)


def _apunta_a_kong(*valores):
    """Un contexto o Dockerfile de Kong, resuelto como camino y no por la forma del texto: el valor (sin espacios
    fuera de `${{ }}`), relativo a la carpeta del archivo o a la raiz del repo, es `despliegue/kong` o un
    `Dockerfile*`/`Containerfile*` adentro. Un prefijo `${{ ... }}/` o `$VAR/` se lee como la raiz del checkout
    (`${{ github.workspace }}/despliegue/kong`)."""
    for v in valores:
        if not isinstance(v, str):
            continue
        v = v.replace("\\", "/").strip().strip("\"'")
        v = re.sub(r"^(?:\$\{\{[^}]*\}\}|\$\{?\w+\}?)/", "", v)
        if not v or re.search(r"\s|\$", v):
            continue
        for base in (_BASE[0], RAIZ):
            try:
                ruta = (base / v).resolve()
            except (OSError, ValueError):
                continue
            if ruta == _KONG or (ruta.parent == _KONG and ruta.name.startswith(("Dockerfile", "Containerfile"))):
                return True
    return False


def _builds_de_yaml(datos, vistos=None):
    """(etiqueta, CONFIG o None) de cada build de Kong en un YAML ya parseado, en cualquier lugar y con cualquier
    orden de claves: `build:` de compose (mapa o abreviado `build: ../kong`; `args` como mapa o lista) y pasos de
    workflow `docker/build-push-action` (`with.context`, `with.file`, `with.build-args`, `with.tags`). Un nodo
    alcanzado por un alias de YAML se cuenta una vez."""
    vistos = set() if vistos is None else vistos
    encontrados = []
    if isinstance(datos, dict):
        if id(datos) in vistos:
            return []
        vistos.add(id(datos))
        build = datos.get("build")
        if build is not None:
            contexto = build if isinstance(build, str) else build.get("context") if isinstance(build, dict) else None
            dockerfile = build.get("dockerfile") if isinstance(build, dict) else None
            if _apunta_a_kong(contexto, dockerfile):
                args = build.get("args") if isinstance(build, dict) else None
                encontrados.append((_etiqueta(datos.get("image")), _config_de_args(args)))
        uses = datos.get("uses")
        if isinstance(uses, str) and "build-push-action" in uses:
            con = datos.get("with") or {}
            tags = [t.strip() for t in re.split(r"[\n,]", str(con.get("tags") or "")) if t.strip()]
            if _apunta_a_kong(con.get("context"), con.get("file")) or any("kong" in t.lower() for t in tags):
                config = _config_de_args(con.get("build-args"))
                encontrados += [(_etiqueta(t), config) for t in tags] or [("?", config)]
        for v in datos.values():
            encontrados += _builds_de_yaml(v, vistos)
    elif isinstance(datos, list):
        if id(datos) in vistos:
            return []
        vistos.add(id(datos))
        for v in datos:
            encontrados += _builds_de_yaml(v, vistos)
    return encontrados


def _nodos_de_build_de_kong(datos, vistos=None):
    """Cuantos nodos del YAML parseado tienen un escalar que apunta a Kong como contexto o Dockerfile (un valor que
    termina en `kong` o en `kong/Dockerfile`), sea cual sea su clave: lo que el criterio de `SIN-CLASIFICAR` compara
    contra las builds que el inventario si leyo. Escalares de YAML, no regex sobre el texto."""
    vistos = set() if vistos is None else vistos
    if not isinstance(datos, (dict, list)) or id(datos) in vistos:
        return 0
    vistos.add(id(datos))
    # `image: aportaya/kong` nombra la imagen, no la construye: no cuenta.
    valores = [v for k, v in datos.items() if k != "image"] if isinstance(datos, dict) else datos
    propio = any(isinstance(v, str) and _apunta_a_kong(v) for v in valores)
    return int(propio) + sum(_nodos_de_build_de_kong(v, vistos) for v in valores)


def _cadena_hcl(texto):
    m = re.match(r'\s*"((?:[^"\\]|\\.)*)"', texto)
    return m.group(1) if m else None


def _bloques_hcl(texto):
    """{nombre: cuerpo} de cada `target "nombre" { ... }` de un docker-bake.hcl (llaves balanceadas)."""
    bloques = {}
    for m in re.finditer(r'\btarget\s+"([^"]+)"\s*\{', texto):
        nivel, j = 1, m.end()
        while j < len(texto) and nivel:
            nivel += {"{": 1, "}": -1}.get(texto[j], 0)
            j += 1
        bloques[m.group(1)] = texto[m.end():j - 1]
    return bloques


def _target_hcl(cuerpo):
    target = {}
    for clave in ("context", "dockerfile"):
        m = re.search(rf"^\s*{clave}\s*=\s*(.+)$", cuerpo, re.M)
        if m:
            target[clave] = _cadena_hcl(m.group(1)) or m.group(1).strip()
    m = re.search(r"^\s*args\s*=\s*\{(.*?)\}", cuerpo, re.M | re.S)
    if m:
        target["args"] = {k: v for k, v in re.findall(r'"?(\w+)"?\s*=\s*"([^"]*)"', m.group(1))}
    m = re.search(r"^\s*tags\s*=\s*\[(.*?)\]", cuerpo, re.M | re.S)
    if m:
        target["tags"] = re.findall(r'"([^"]*)"', m.group(1))
    m = re.search(r"^\s*inherits\s*=\s*\[(.*?)\]", cuerpo, re.M | re.S)
    if m:
        target["inherits"] = re.findall(r'"([^"]*)"', m.group(1))
    return target


def _builds_de_bake(targets):
    """(etiqueta, CONFIG o None) por tag de cada target de bake de Kong, con `inherits` resuelto."""
    def resuelto(nombre, pila=()):
        t = dict(targets.get(nombre) or {})
        for padre in t.get("inherits", []):
            if padre not in pila:
                base = resuelto(padre, pila + (nombre,))
                t = {**base, **t, "args": {**base.get("args", {}), **t.get("args", {})}}
        return t
    encontrados = []
    for nombre in targets:
        t = resuelto(nombre)
        if _apunta_a_kong(t.get("context"), t.get("dockerfile")) or any("kong" in x.lower() for x in t.get("tags", [])):
            config = (t.get("args") or {}).get("CONFIG")
            encontrados += [(_etiqueta(x), config) for x in t.get("tags", [])] or [("?", config)]
    return encontrados


def _archivos_del_repo():
    """Todo archivo de texto del arbol que git no ignora (rastreado o no) y que menciona `kong`, menos los registros
    de trabajo excluidos arriba. Sin git no hay inventario: falla, no se achica en silencio."""
    salida = subprocess.run(["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"], cwd=RAIZ,
                            check=True, capture_output=True).stdout.decode("utf-8", "surrogateescape")
    for nombre in sorted(set(filter(None, salida.split("\0")))):
        partes = pathlib.PurePosixPath(nombre).parts
        if partes[:2] == ("docs", "trabajo") and ("evidencia" in partes or nombre.endswith(_NARRATIVA_DE_TRABAJO)):
            continue
        ruta = RAIZ / nombre
        if not ruta.is_file() or ruta.stat().st_size > 2_000_000:
            continue
        crudo = ruta.read_bytes()
        if b"\0" in crudo[:8192] or b"kong" not in crudo.lower():
            continue
        yield ruta


def _build_arg_entre_comillas(linea):
    """True si algun `--build-arg` de la linea esta DENTRO de comillas: en una cadena (`ARGS="--build-arg CONFIG=x"`)
    o como elemento de una lista (`["docker", "build", "--build-arg", ...]`). Ahi el comando real se arma en otro
    lado (expansion de variable, subprocess) y el inventario no lo puede leer."""
    for m in re.finditer(r"--build-arg", linea):
        comilla = None
        for c in linea[:m.start()]:
            if comilla is None and c in "\"'":
                comilla = c
            elif c == comilla:
                comilla = None
        if comilla is not None:
            return True
    return False


def _construcciones_de_kong():
    """(archivo, etiqueta, CONFIG o None) de cada construccion de la imagen de Kong en las fuentes de despliegue:
    comandos de build (cualquier constructor y forma, ver `_es_build`), `build:` de compose y pasos
    `docker/build-push-action` (YAML parseado), y targets de bake (`*.hcl`, `docker-bake*.json`). Comentarios
    incluidos: son los comandos que la gente copia. Lo que menciona Kong y el inventario no deja clasificar (un YAML,
    HCL o JSON que no se lee, o mas nodos que apuntan a Kong que builds leidas) sale como `SIN-CLASIFICAR`."""
    archivos = list(_archivos_del_repo())
    builds = []
    for archivo in archivos:
        if archivo.name == "test_generar_gateway.py":
            continue
        texto = archivo.read_text(encoding="utf-8", errors="replace")
        origen = str(archivo.relative_to(RAIZ))
        de_kong = "despliegue/kong" in origen
        _BASE[0] = archivo.parent
        menciona_kong = "kong" in texto.lower()
        # Une las continuaciones de linea (`\` al final, con o sin `#` de comentario en la siguiente).
        for linea in re.sub(r"\\\n\s*#?\s*", " ", texto).splitlines():
            tokens = _tokens(linea)
            # Ronda 8: lo que el inventario no puede leer sale SIN-CLASIFICAR (nunca se da por bueno).
            if _build_arg_entre_comillas(linea):
                builds.append((origen, "SIN-CLASIFICAR", "--build-arg dentro de una cadena o de una lista"))
            for segmento in _segmentos(tokens):
                if _es_build(segmento) and (de_kong or "kong" in " ".join(segmento).lower()):
                    if any(t in ("-f", "--file") and siguiente == "-" for t, siguiente in zip(segmento, segmento[1:])) \
                            or "--file=-" in segmento or "-f-" in segmento:
                        builds.append((origen, "SIN-CLASIFICAR", "Dockerfile por stdin (-f -)"))
                    etiquetas, config = _docker_build(segmento)
                    builds += [(origen, e, config) for e in etiquetas]
        if archivo.suffix in (".yml", ".yaml") and menciona_kong and "github/workflows" in origen.replace("\\", "/"):
            # `docker/bake-action` con `set: <target>.args.CONFIG=x` (R7-8): el valor pisa al del hcl.
            for valor in re.findall(r"(?m)^[ \t-]*(?:set|[\w.-]*\.args\.CONFIG)\s*[:=].*$", texto):
                for config in re.findall(r"\.args\.CONFIG=([^\s,'\"]+)", valor):
                    builds.append((origen, "?", config))
        if archivo.suffix in (".yml", ".yaml") and menciona_kong:
            try:
                datos = gg.yaml.safe_load(texto)
            except gg.yaml.YAMLError:
                builds.append((origen, "SIN-CLASIFICAR", "YAML ilegible que menciona kong"))
                continue
            leidas = _builds_de_yaml(datos)
            builds += [(origen, etiqueta, config) for etiqueta, config in leidas]
            nodos = _nodos_de_build_de_kong(datos)
            if nodos > len(leidas):
                builds.append((origen, "SIN-CLASIFICAR", f"{nodos} nodos apuntan a kong, {len(leidas)} builds leidas"))
        elif archivo.suffix == ".hcl" or (archivo.suffix == ".json" and "bake" in archivo.name.lower()):
            try:
                if archivo.suffix == ".json":
                    targets = (__import__("json").loads(texto) or {}).get("target", {})
                else:
                    targets = {n: _target_hcl(c) for n, c in _bloques_hcl(texto).items()}
                leidas = _builds_de_bake(targets)
            except (ValueError, AttributeError, TypeError):
                leidas = []
            builds += [(origen, etiqueta, config) for etiqueta, config in leidas]
            if menciona_kong and not leidas:
                builds.append((origen, "SIN-CLASIFICAR", "archivo de bake que menciona kong sin target leido"))
    return builds


def _instrucciones_dockerfile(texto):
    """[(INSTRUCCION, argumentos)] de un Dockerfile, con continuaciones unidas y sin comentarios."""
    sin_comentarios = "\n".join(l for l in texto.splitlines() if not l.lstrip().startswith("#"))
    unidas = re.sub(r"\\\n", " ", sin_comentarios)
    return [(m.group(1).upper(), m.group(2).strip()) for m in re.finditer(r"^\s*(\w+)\s+(.*)$", unidas, re.M)]


class GenerarGatewayTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.local = gg.configuracion("local")
        cls.test = gg.configuracion("test")
        cls.desplegado = gg.configuracion("produccion")
        cls.rutas = _rutas(cls.local)

    def test_una_route_por_prefijo_real_y_nada_mas(self):
        generales = {(s, r["paths"][0]) for s, r in self.rutas.values()
                     if "--publico--" not in r["name"] and "--simulador--" not in r["name"]
                     and "--en-vivo--" not in r["name"]}
        esperadas = {
            (gg.anfitrion(svc), gg._regex_prefijo(p))
            for svc, prefijos in PREFIJOS.items()
            for p in set(prefijos) | set(RUTAS_SENSIBLES.get(svc, []))
        }
        self.assertEqual(generales, esperadas)

    def test_sesion_limita_refresh_y_rotacion_del_factor(self):
        _, ruta = self.rutas["identidad--sesion"]
        self.assertIn("rate-limiting", [p["name"] for p in ruta["plugins"]])
        self.assertEqual(_camino(ruta, "/api/v1/sesion/factores/totp/rotacion"),
                         "/sesion/factores/totp/rotacion")

    def test_un_service_por_servicio_y_balanceador_solo_con_varias_replicas(self):
        """Con una sola replica no hay a quien balancear: el service apunta directo al contenedor."""
        balanceados = {gg.anfitrion(s) for s, n in REPLICAS_GATEWAY.items() if n > 1}
        self.assertTrue(balanceados)
        for config, con_upstream in ((self.local, balanceados), (self.test, set()), (self.desplegado, set())):
            self.assertEqual(sorted(s["name"] for s in config["services"]), sorted(gg.anfitrion(s) for s in PREFIJOS))
            self.assertEqual({u["name"] for u in config["upstreams"]}, {f"{s}.upstream" for s in con_upstream})
            for s in config["services"]:
                if s["name"] in con_upstream:
                    self.assertEqual((s["host"], s["retries"]), (f"{s['name']}.upstream", 2))
                else:
                    self.assertEqual((s["host"], s["retries"]), (s["name"], 0))
                # Lo que corta a un servicio colgado: sin esto, un pedido espera para siempre.
                self.assertEqual(s["connect_timeout"], 3000, s["name"])
                self.assertLessEqual(s["read_timeout"], gg.TIMEOUT_EN_VIVO_MS, s["name"])

    def test_el_camino_se_reescribe_como_strip_prefix_2(self):
        _, aportes = self.rutas["aportes--aportes"]
        self.assertEqual(_camino(aportes, "/api/v1/aportes"), "/aportes")
        self.assertEqual(_camino(aportes, "/api/v1/aportes/123/x"), "/aportes/123/x")
        self.assertIsNone(_camino(aportes, "/api/v1/aportesX"))
        self.assertIsNone(_camino(aportes, "/aportes"))
        transformador = next(p for p in self.local["plugins"] if p["name"] == "request-transformer")
        self.assertEqual(transformador["config"]["replace"]["uri"], "$(uri_captures.camino)")

    def test_las_rutas_protegidas_llevan_jwt_por_kid_sin_query_ni_cookie(self):
        for nombre, (_, r) in self.rutas.items():
            if "--publico--" in nombre or "--en-vivo--" in nombre:
                continue
            jwt = _plugins(r).get("jwt")
            self.assertIsNotNone(jwt, nombre)
            self.assertEqual(jwt["key_claim_name"], "kid")
            self.assertEqual(jwt["claims_to_verify"], ["exp"])
            self.assertEqual(jwt["uri_param_names"], [])
            self.assertEqual(jwt["cookie_names"], [])

    def test_las_publicas_salen_de_publico_y_no_llevan_jwt(self):
        publicas = {n: r for n, (_, r) in self.rutas.items() if "--publico--" in n}
        self.assertIn("identidad--publico--autenticar", publicas)
        self.assertIn("aportes--publico--recibirwebhookpasarela", publicas)
        login = publicas["identidad--publico--autenticar"]
        self.assertEqual(login["methods"], ["POST"])
        self.assertEqual(_camino(login, "/api/v1/sesiones"), "/sesiones")
        self.assertIsNone(_camino(login, "/api/v1/sesiones/otra"))
        # H4.S3.M4: subirDocumento se muda con el expediente a kyc, con el mismo camino publico (98.1.3).
        self.assertNotIn("identidad--publico--subirdocumento", publicas)
        documentos = publicas["kyc--publico--subirdocumento"]
        self.assertEqual(_camino(documentos, "/api/v1/usuarios/abc/documentos"), "/usuarios/abc/documentos")
        self.assertIsNone(_camino(documentos, "/api/v1/usuarios/a/b/documentos"))
        for nombre, r in publicas.items():
            self.assertNotIn("jwt", _plugins(r), nombre)
            self.assertGreater(r["regex_priority"], gg.PRIORIDAD_SENSIBLE, nombre)
        # El JWKS es @Publico pero no sale por /api/v1.
        self.assertFalse(any("jwks" in n for n in publicas))

    def test_rate_limit_en_toda_route_bajo_rutas_sensibles(self):
        for nombre, (servicio, r) in self.rutas.items():
            if "--en-vivo--" in nombre:
                continue  # su limite propio por minuto lo prueba test_el_canal_en_vivo_*
            if nombre in AVISOS:
                continue  # los suyos los prueba test_los_avisos_de_la_pasarela_*
            limite = _plugins(r).get("rate-limiting")
            camino_de_la_route = r["paths"][0]
            sensible = any(
                gg._regex_prefijo(s) == camino_de_la_route
                or (camino_de_la_route.startswith(f"~{gg.PREFIJO_PUBLICO}(?<camino>{re.escape(s)}/")
                    or camino_de_la_route == gg._regex_exacto(s))
                for svc, ss in RUTAS_SENSIBLES.items() if gg.anfitrion(svc) == servicio for s in ss
            )
            if sensible:
                self.assertIsNotNone(limite, nombre)
                self.assertEqual(limite["second"], 10)
                self.assertEqual(limite["policy"], "redis")
                self.assertFalse(limite["fault_tolerant"], nombre)
            else:
                self.assertIsNone(limite, nombre)
        self.assertIn("rate-limiting", _plugins(self.rutas["identidad--publico--autenticar"][1]))

    def test_los_avisos_de_la_pasarela_llevan_tope_de_frecuencia_y_de_tamano(self):
        for perfil, config in (("local", self.local), ("test", self.test), ("produccion", self.desplegado)):
            rutas = {r["name"]: r for s in config["services"] for r in s["routes"]}
            for nombre in AVISOS:
                plugins = _plugins(rutas[nombre])
                self.assertEqual(set(plugins), {"rate-limiting", "request-size-limiting"}, (perfil, nombre))
                limite = plugins["rate-limiting"]
                # Por IP y sin Redis: si Redis cae, los pagos siguen entrando. Mas alto que el de las rutas sensibles.
                self.assertEqual((limite["limit_by"], limite["policy"]), ("ip", "local"), nombre)
                self.assertNotIn("redis", limite)
                self.assertGreater(limite["second"], gg.LIMITE_SENSIBLE_POR_SEGUNDO)
                self.assertLess(limite["second"], gg.LIMITE_GLOBAL_POR_SEGUNDO)
                tamano = plugins["request-size-limiting"]
                self.assertEqual(tamano["size_unit"], "kilobytes")
        # Ninguna otra route lleva el de tamano, y las dos operaciones existen: un nombre mal escrito no deja una sin tope.
        con_tamano = {n for n, (_, r) in self.rutas.items() if "request-size-limiting" in _plugins(r)}
        self.assertEqual(con_tamano, AVISOS)

    def test_el_tope_de_tamano_admite_el_cuerpo_mas_grande_del_contrato(self):
        for servicio, camino in (("aportes", "/pagos/webhooks/{proveedorCodigo}"),
                                 ("nucleo-financiero", "/billetera/avisos-de-recarga/{proveedorCodigo}")):
            contrato = yaml.safe_load((RAIZ / f"servicios/{servicio}/src/main/resources/openapi/{servicio}.yaml").read_text("utf-8"))
            cuerpo = contrato["paths"][camino]["post"]["requestBody"]["content"]["text/plain"]["schema"]
            self.assertLessEqual(cuerpo["maxLength"] * 4, gg.TOPE_DE_AVISO_KB * 1024, servicio)

    # --- Ola 3 · L2 (H3.S2.M6, ADR-071): el canal en vivo del chat ------------------------------------------
    def test_el_canal_en_vivo_es_una_route_exacta_get_sin_jwt_con_limite_por_ip(self):
        for config in (self.local, self.test, self.desplegado):
            rutas = _rutas(config)
            _, r = rutas["conversaciones--en-vivo--conversaciones-tiempo-real"]
            self.assertEqual(r["methods"], ["GET"])
            self.assertNotIn("jwt", _plugins(r))
            limite = _plugins(r)["rate-limiting"]
            self.assertEqual(limite["limit_by"], "ip")
            self.assertEqual(limite["minute"], gg.LIMITE_EN_VIVO_POR_MINUTO)
            self.assertEqual(limite["policy"], "redis")
            self.assertFalse(limite["fault_tolerant"])
            self.assertNotIn("protocols", r)  # ws/wss es de Enterprise; Kong OSS pasa el Upgrade por http
            self.assertEqual(_camino(r, "/api/v1/conversaciones/tiempo-real"), "/conversaciones/tiempo-real")
            self.assertIsNone(_camino(r, "/api/v1/conversaciones/tiempo-real/boletos"))
            self.assertIsNone(_camino(r, "/api/v1/conversaciones/tiempo-realX"))
            # Ninguna otra route queda sin jwt por esto: solo la exacta y solo GET.
            sin_jwt = [n for n, (_, x) in rutas.items()
                       if "jwt" not in _plugins(x) and "--publico--" not in n]
            self.assertEqual(sin_jwt, ["conversaciones--en-vivo--conversaciones-tiempo-real"])

    def test_el_canal_en_vivo_gana_al_prefijo_y_el_boleto_sigue_con_jwt(self):
        url = gg.PREFIJO_PUBLICO + "/conversaciones/tiempo-real"
        for config in (self.local, self.test, self.desplegado):
            self.assertEqual(self._ganadora(config, url, "GET")[1]["name"],
                             "conversaciones--en-vivo--conversaciones-tiempo-real")
            # Otro metodo sobre el mismo camino cae en el prefijo, con jwt.
            self.assertIn("jwt", _plugins(self._ganadora(config, url, "POST")[1]))
            boletos = self._ganadora(config, url + "/boletos", "POST")[1]
            self.assertIn("jwt", _plugins(boletos))

    def test_el_servicio_del_canal_en_vivo_tolera_dos_latidos(self):
        for config in (self.local, self.test, self.desplegado):
            servicios = {s["name"]: s for s in config["services"]}
            self.assertGreaterEqual(servicios["conversaciones"]["read_timeout"], 75000)
            self.assertGreaterEqual(servicios["conversaciones"]["write_timeout"], 75000)
            self.assertEqual(servicios["aportes"]["read_timeout"], 15000)

    def test_el_sub_prefijo_sensible_gana_al_prefijo(self):
        _, retiros = self.rutas["nucleo-financiero--billetera-retiros"]
        _, billetera = self.rutas["nucleo-financiero--billetera"]
        self.assertGreater(retiros["regex_priority"], billetera["regex_priority"])

    # --- H4.S3.M4: prefijos de un servicio debajo del prefijo de otro (kyc bajo identidad) -------------------
    def test_cada_operacion_de_cada_contrato_llega_a_su_dueno(self):
        # Gana una sola route (traditional_compatible no desempata por created_at) y es la del servicio que
        # declara la operacion. En produccion las rutas solo-de-test (el simulador y la verificacion de prueba,
        # despliegue/kong/rutas-solo-test.yml) las corta el bloqueo 404 a proposito (H3.S2.M6, H3.S2.M7); ese
        # bloqueo lo prueban sus propias pruebas de abajo.
        solo_test = {(r["servicio"], r["camino"]) for r in gg.RUTAS_SOLO_TEST}
        for entorno, config in (("local", self.local), ("test", self.test), ("produccion", self.desplegado)):
            for servicio in PREFIJOS:
                for contrato in sorted((gg.SERVICIOS / gg.anfitrion(servicio)).glob("src/main/resources/openapi/*.yaml")):
                    for camino, metodos in (gg.yaml.safe_load(contrato.read_text(encoding="utf-8")).get("paths") or {}).items():
                        if entorno == "produccion" and any(
                                s == servicio and (camino == c or camino.startswith(c + "/")) for s, c in solo_test):
                            continue
                        for metodo, op in metodos.items():
                            if not (isinstance(op, dict) and "operationId" in op):
                                continue
                            url = gg.PREFIJO_PUBLICO + _camino_ejemplo(camino)
                            dueno, r = self._ganadora(config, url, metodo.upper())
                            self.assertEqual(dueno, gg.anfitrion(servicio), (entorno, metodo, camino, r["name"]))

    def test_kyc_gana_sus_sub_rutas_e_identidad_conserva_las_vecinas(self):
        uuid = "00000000-0000-4000-8000-000000000000"
        for camino in (f"/usuarios/{uuid}/documentos", f"/usuarios/{uuid}/documento/fecha-expiracion",
                       f"/usuarios/{uuid}/verificacion", f"/usuarios/{uuid}/titularidad/verificacion",
                       f"/usuarios/verificaciones/correo/{uuid}/borrador", "/identidad/verificaciones",
                       f"/identidad/verificaciones/{uuid}/fotos/frente/contenido", "/kyc/borradores/consulta"):
            # Por metodo: una operacion publica (subirDocumento, POST) tiene su route propia, tambien de kyc.
            for metodo in gg.CORS_METODOS:
                servicio, _ = self._ganadora(self.local, gg.PREFIJO_PUBLICO + camino, metodo)
                self.assertEqual(servicio, "kyc", (camino, metodo))
        # Limite e invalido: lo que solo se parece a una sub-ruta de kyc sigue en identidad.
        for camino in (f"/usuarios/{uuid}/kyc", "/usuarios/yo/perfil", "/usuarios/titulares/consulta",
                       f"/usuarios/verificaciones/correo/{uuid}/confirmacion", f"/usuarios/{uuid}/documentosX",
                       f"/usuarios/{uuid}/verificaciones", "/usuarios//documentos", "/identidad/participantes/busquedas",
                       f"/identidad/medidas-cuenta/{uuid}", f"/identidad/contactos/grupos/{uuid}/integrantes/{uuid}",
                       "/identidad/verificacionesX", "/usuarios-internos"):
            for metodo in gg.CORS_METODOS:
                servicio, _ = self._ganadora(self.local, gg.PREFIJO_PUBLICO + camino, metodo)
                self.assertEqual(servicio, "identidad", (camino, metodo))
        # Las sub-rutas de kyc que vivian bajo `/usuarios` (sensible) conservan el corte por tasa.
        for nombre, (servicio, r) in self.rutas.items():
            if servicio == "kyc" and "/usuarios" in r["paths"][0]:
                self.assertIn("rate-limiting", _plugins(r), nombre)

    def test_prefijo_con_parametro_es_un_segmento(self):
        route = {"paths": [gg._regex_prefijo("/usuarios/{usuarioId}/documentos")]}
        # Correcto.
        self.assertEqual(_camino(route, "/api/v1/usuarios/abc/documentos"), "/usuarios/abc/documentos")
        self.assertEqual(_camino(route, "/api/v1/usuarios/abc/documentos/1"), "/usuarios/abc/documentos/1")
        # Limite: el parametro de un solo caracter; la barra final.
        self.assertEqual(_camino(route, "/api/v1/usuarios/a/documentos"), "/usuarios/a/documentos")
        self.assertEqual(_camino(route, "/api/v1/usuarios/a/documentos/"), "/usuarios/a/documentos/")
        # Invalido: parametro vacio, dos segmentos, sufijo pegado, el nombre literal del parametro no es especial.
        for url in ("/api/v1/usuarios//documentos", "/api/v1/usuarios/a/b/documentos",
                    "/api/v1/usuarios/a/documentosX", "/usuarios/a/documentos"):
            self.assertIsNone(_camino(route, url), url)
        self.assertNotIn("{", route["paths"][0])
        # Un prefijo sin parametro queda igual que antes.
        self.assertEqual(gg._regex_prefijo("/aportes"), "~/api/v1(?<camino>/aportes(?:/.*)?)$")

    def test_prioridad_del_prefijo_anidado_con_modelo_sintetico(self):
        # Modelo sintetico (no es el real): `b` tiene sub-rutas debajo de los prefijos de `a`.
        prefijos = {"a": ["/x", "/x-y", "/z"], "b": ["/b", "/x/{id}/hoja", "/z/w"], "c": ["/q/r"]}
        sensibles = {"a": ["/x", "/z/sub"]}
        # Correcto: anidado bajo otro servicio, por encima del general y del sub-prefijo sensible.
        self.assertTrue(gg.anidado_bajo_otro("b", "/x/{id}/hoja", prefijos))
        self.assertTrue(gg.anidado_bajo_otro("b", "/z/w", prefijos))
        self.assertEqual(gg.prioridad_de_prefijo("b", "/x/{id}/hoja", prefijos, sensibles), gg.PRIORIDAD_ANIDADA)
        self.assertGreater(gg.PRIORIDAD_ANIDADA, gg.PRIORIDAD_SENSIBLE)
        self.assertLess(gg.PRIORIDAD_ANIDADA, gg.PRIORIDAD_PUBLICA)
        # Limite: el mismo prefijo, un prefijo que solo comparte el comienzo del texto, y el sub-prefijo
        # sensible del propio servicio (no es de otro): no son anidados.
        self.assertFalse(gg.anidado_bajo_otro("a", "/x", prefijos))
        self.assertFalse(gg.anidado_bajo_otro("a", "/x-y", prefijos))
        self.assertEqual(gg.prioridad_de_prefijo("a", "/z/sub", prefijos, sensibles), gg.PRIORIDAD_SENSIBLE)
        self.assertEqual(gg.prioridad_de_prefijo("a", "/x", prefijos, sensibles), gg.PRIORIDAD_GENERAL)
        # Invalido: nadie cubre un prefijo propio ni uno sin vecino.
        self.assertFalse(gg.anidado_bajo_otro("b", "/b", prefijos))
        self.assertFalse(gg.anidado_bajo_otro("c", "/q/r", prefijos))
        self.assertEqual(gg.prioridad_de_prefijo("c", "/q/r", prefijos, sensibles), gg.PRIORIDAD_GENERAL)
        # `{param}` del general acepta cualquier segmento; un segmento distinto no.
        self.assertTrue(gg._cubre("/u/{id}", "/u/1/h"))
        self.assertFalse(gg._cubre("/u/{id}/h", "/u/1/g/x"))

    def test_replicas_solo_en_local(self):
        targets = {u["name"]: [t["target"] for t in u["targets"]] for u in self.local["upstreams"]}
        self.assertEqual(targets["aportes.upstream"], ["aportes:8080", "aportes-2:8080"][: REPLICAS_GATEWAY["aportes"]])
        for config in (self.test, self.desplegado):
            self.assertEqual(config["upstreams"], [], "con una sola replica no hay a quien balancear")

    def test_upstreams_con_salud_activa_y_pasiva(self):
        for u in self.local["upstreams"]:
            # round-robin: least-connections de Kong 3.9.1 da 500 en el failover (ADR-060 §9).
            self.assertEqual(u["algorithm"], "round-robin")
            activa = u["healthchecks"]["active"]
            self.assertEqual(activa["http_path"], "/actuator/health/readiness")
            self.assertGreater(activa["healthy"]["interval"], 0)
            self.assertGreater(activa["unhealthy"]["interval"], 0)
            pasiva = u["healthchecks"]["passive"]["unhealthy"]
            self.assertEqual(pasiva["tcp_failures"], 1)
            # 0 = no cuenta: un 5xx que contesta el servicio suele ser de una dependencia suya.
            self.assertEqual(pasiva["http_failures"], 0)

    def test_cors_local_y_desplegado_sin_origenes_fijos(self):
        cors = lambda c: next(p for p in c["plugins"] if p["name"] == "cors")["config"]  # noqa: E731
        self.assertEqual(cors(self.local)["origins"], [r"^http://localhost:4200$"])
        self.assertRegex("http://localhost:4200", cors(self.local)["origins"][0])
        self.assertNotRegex("http://localhost:42000", cors(self.local)["origins"][0])
        self.assertEqual(cors(self.desplegado)["origins"], [])
        self.assertEqual(cors(self.test)["origins"], [])
        self.assertFalse(cors(self.local)["credentials"])

    def test_opentelemetry_al_collector_como_kong_con_w3c(self):
        # PED-D3: el Collector del lote D (despliegue/observabilidad) recibe OTLP/HTTP en otel-collector:4318.
        for config in (self.local, self.test, self.desplegado):
            otel = next(p for p in config["plugins"] if p["name"] == "opentelemetry")["config"]
            self.assertEqual(otel["traces_endpoint"], "http://otel-collector:4318/v1/traces")
            self.assertEqual(otel["resource_attributes"], {"service.name": "kong"})
            self.assertEqual(otel["propagation"]["extract"], ["w3c"])
            self.assertEqual(otel["propagation"]["default_format"], "w3c")

    def test_la_clave_publica_no_se_versiona(self):
        for config in (self.local, self.test, self.desplegado):
            for consumidor in config["consumers"]:
                self.assertNotIn("jwt_secrets", consumidor)

    def test_lo_versionado_esta_al_dia(self):
        self.assertEqual([e for e, _ in gg.SALIDAS], ["local", "test", "produccion"])
        for entorno, salida in gg.SALIDAS:
            self.assertEqual(salida.read_text(encoding="utf-8"), gg.emitir(entorno), salida.name)

    def test_la_sonda_sin_token_usa_un_prefijo_de_negocio(self):
        sondas = json.dumps(gg.coleccion_de_humo(), ensure_ascii=False)
        self.assertNotRegex(sondas, r"/envios-fallidos/[a-z-]+ sin token")

    def test_toda_route_captura_camino(self):
        # Sin `camino`, el request-transformer global deja el URI vacio y Kong responde 500.
        for config in (self.local, self.test, self.desplegado):
            todas = [r for s in config["services"] for r in s["routes"]] + config["routes"]
            for r in todas:
                for p in r["paths"]:
                    self.assertIn("(?<camino>", p, r["name"])

    def test_la_coleccion_de_humo_cubre_cada_servicio_y_cada_publica(self):
        humo = gg.coleccion_de_humo()
        carpetas = {c["name"]: c["item"] for c in humo["item"]}
        sin_token = next(v for k, v in carpetas.items() if k.startswith("2"))
        self.assertEqual(len(sin_token), len(PREFIJOS))
        abiertas = next(v for k, v in carpetas.items() if k.startswith("3"))
        self.assertEqual(len(abiertas), sum(len(v) for v in gg.operaciones_publicas().values()))
        self.assertEqual(gg.SALIDA_HUMO.read_text(encoding="utf-8"), gg.emitir_humo())

    # --- H3.S2.M6: la pasarela simulada solo fuera de produccion ---------------------------------
    def _ganadora(self, config, url, metodo=None):
        """La route que Kong 3.9.1 elige para `url`: entre las que matchean (path y, si la route tiene `methods`, el
        metodo), la de mayor prioridad REAL del router (_prioridad_kong, no `regex_priority` crudo: H3.S2.M7 ronda 3,
        punto 4 de EJEC-B11). Sin `metodo`, la ganadora tiene que ser la MISMA para todos los metodos de CORS: una route
        con `methods` le gana a la que no los tiene aunque su regex_priority sea menor."""
        if metodo is None:
            ganadoras = {m: self._ganadora(config, url, m) for m in gg.CORS_METODOS}
            nombres = {m: r["name"] for m, (_, r) in ganadoras.items()}
            self.assertEqual(len(set(nombres.values())), 1, (url, nombres))
            return next(iter(ganadoras.values()))
        candidatas = [(s["name"], r) for s in config["services"] for r in s["routes"]]
        candidatas += [(r.get("service"), r) for r in config["routes"]]
        matchean = [(svc, r) for svc, r in candidatas
                    if _camino(r, url) is not None and (not r.get("methods") or metodo in r["methods"])]
        self.assertTrue(matchean, (url, metodo))
        mejor = max(_prioridad_kong(r) for _, r in matchean)
        ganadoras = [(svc, r) for svc, r in matchean if _prioridad_kong(r) == mejor]
        self.assertEqual(len(ganadoras), 1, (url, metodo, [r["name"] for _, r in ganadoras]))
        return ganadoras[0]

    def test_error_del_borde_con_el_contrato_de_la_casa(self):
        # H3.S2.M8: 502, 503 y 504 que genera Kong salen como ErrorApi ({codigo, mensaje, trazaId}) con codigos
        # estables AP-BOR-0n, en los tres artefactos, y el servicio que responde su propio 5xx no se toca.
        self.assertEqual({s: c for s, (c, _) in gg.ERRORES_DEL_BORDE.items()},
                         {502: "AP-BOR-01", 503: "AP-BOR-02", 504: "AP-BOR-03"})
        for estado, (codigo, mensaje) in gg.ERRORES_DEL_BORDE.items():
            # se concatenan en un literal Lua y en JSON sin escapar: nada que rompa ninguno de los dos
            self.assertFalse(set(mensaje) & set('"\\\n\''), (estado, mensaje))
            self.assertIn(f'[{estado}] = {{"{codigo}", "{mensaje}"}}', gg.ERROR_DEL_BORDE_ENCABEZADO)
            self.assertNotRegex(mensaje.lower(), r"kong|upstream|peer|balancer|nginx", mensaje)
        self.assertIn('kong.response.get_source() == "service" then return end', gg.ERROR_DEL_BORDE_ENCABEZADO)
        self.assertIn('kong.response.get_header("X-Request-Id")', gg.ERROR_DEL_BORDE_ENCABEZADO)
        for config in (self.local, self.test, self.desplegado):
            nombres = [p["name"] for p in config["plugins"]]
            self.assertEqual(nombres.count("post-function"), 1)
            # despues de correlation-id en el archivo (el orden real lo fija la PRIORITY: -1000 < 100001)
            self.assertGreater(nombres.index("post-function"), nombres.index("correlation-id"))

    def test_error_del_borde_valida_el_traza_id_como_el_pre_function(self):
        # El trazaId se concatena en JSON: solo pasa un UUID o 32 hex (los dos patrones Lua del pre-function).
        patrones = re.findall(r't:match\("(\^[^"]+\$)"\)', gg.ERROR_DEL_BORDE_ENCABEZADO)
        self.assertEqual(patrones, re.findall(r'v:match\("(\^[^"]+\$)"\)', gg.VALIDAR_X_REQUEST_ID))
        regex = [re.compile(p.replace("%x", "[0-9a-fA-F]").replace("%-", "-")) for p in patrones]
        def pasa(v): return any(r.match(v) for r in regex)
        self.assertTrue(pasa(gg.UUID_DE_PRUEBA))              # correcto
        self.assertTrue(pasa("0b1c2d3e00004000800000000000beef"))  # limite: 32 hex
        for malo in ['x"}', gg.UUID_DE_PRUEBA + '"', "", "0" * 33, '<script>alert(1)</script>']:  # invalido
            self.assertFalse(pasa(malo), malo)

    def test_la_lista_blanca_de_la_guardia_admite_lo_que_emite_el_generador(self):
        # H3.S2.M7, ronda 3: en produccion inyectar.lua solo admite el request-transformer global con ESTA uri y el
        # pre-function global con ESTE codigo (por huella). Si el generador cambia alguno, la imagen de produccion no
        # arranca: este test lo avisa antes, sin Docker.
        import hashlib
        guardia = (RAIZ / "despliegue/kong/inyectar.lua").read_text(encoding="utf-8")
        uri = re.search(r'^local URI_GLOBAL = "([^"]*)"$', guardia, re.M).group(1)
        huella = re.search(r'^local HUELLA_PRE_FUNCTION = "([0-9a-f]{32})"', guardia, re.M).group(1)
        globales = {p["name"]: p for p in self.desplegado["plugins"]}
        self.assertEqual(globales["request-transformer"], {"name": "request-transformer", "config": {"replace": {"uri": uri}}})
        self.assertEqual(globales["pre-function"], {"name": "pre-function", "config": {"access": [gg.VALIDAR_X_REQUEST_ID]}})
        self.assertEqual(hashlib.md5(gg.VALIDAR_X_REQUEST_ID.encode("utf-8")).hexdigest(), huella)
        # El pre-function de una route solo puede ser el mismo codigo mas la espera larga, tambien por huella.
        espera = re.search(r'^local HUELLA_ESPERA_LARGA = "([0-9a-f]{32})"', guardia, re.M).group(1)
        self.assertEqual(hashlib.md5(gg.ESPERA_LARGA.encode("utf-8")).hexdigest(), espera)
        propios = [p for s in self.desplegado["services"] for x in [s, *s["routes"]] for p in x.get("plugins", [])]
        propios += [p for r in self.desplegado["routes"] for p in r.get("plugins", [])]
        propios = [p for p in propios if p["name"] == "pre-function"]
        self.assertTrue(propios)
        for p in propios:
            self.assertEqual(p, {"name": "pre-function", "config": {"access": [gg.VALIDAR_X_REQUEST_ID, gg.ESPERA_LARGA]}})
        # H3.S2.M8: el post-function global del error del borde, con ESTE codigo en ESTAS dos fases (por huella).
        huellas = dict(re.findall(r'^  (header_filter|body_filter) = "([0-9a-f]{32})"', guardia, re.M))
        self.assertEqual(globales["post-function"], {"name": "post-function", "config": {
            "header_filter": [gg.ERROR_DEL_BORDE_ENCABEZADO], "body_filter": [gg.ERROR_DEL_BORDE_CUERPO]}})
        self.assertEqual(huellas, {
            "header_filter": hashlib.md5(gg.ERROR_DEL_BORDE_ENCABEZADO.encode("utf-8")).hexdigest(),
            "body_filter": hashlib.md5(gg.ERROR_DEL_BORDE_CUERPO.encode("utf-8")).hexdigest()})
        # Todo plugin que emite el generador (global, de service o de route) esta en la lista blanca de la guardia.
        bloque = re.search(r"^local PLUGINS_SIN_CAMINO = \{(.*?)\}", guardia, re.M | re.S).group(1)
        libres = set(re.findall(r'\["([a-z-]+)"\]|\b([a-z]+) = true', bloque))
        libres = {a or b for a, b in libres}
        emitidos = {p["name"] for p in self.desplegado["plugins"]}
        emitidos |= {p["name"] for s in self.desplegado["services"] for x in [s, *s["routes"]] for p in x.get("plugins", [])}
        emitidos |= {p["name"] for r in self.desplegado["routes"] for p in r.get("plugins", [])}
        self.assertLessEqual(emitidos, libres | {"request-transformer", "pre-function", "post-function"}, emitidos - libres)
        # Toda route que reenvia: strip_path false, sin path_handling, y paths ~/api/v1(?<camino>...)$.
        for s in self.desplegado["services"]:
            self.assertFalse({"path", "url"} & set(s), s["name"])
            for r in s["routes"]:
                self.assertIs(r["strip_path"], False, r["name"])
                self.assertNotIn("path_handling", r, r["name"])
                for p in r["paths"]:
                    self.assertTrue(p.startswith("~" + gg.PREFIJO_PUBLICO + "(?<camino>") and p.endswith(")$"), (r["name"], p))

    def test_las_salidas_de_kong_que_admite_la_guardia_son_las_del_generador(self):
        # H3.S2.M7, ronda 4 (Z1, Z2 de REV-B10): en produccion inyectar.lua solo admite los plugins globales que emite el
        # generador (por huella canonica, sin cors.config.origins), el healthcheck activo a ESTE camino y redis con ESTE
        # destino. Si el generador cambia alguno, la imagen de produccion no arranca: este test lo avisa sin Docker.
        import hashlib

        def canonico(v):  # la misma serializacion que `canonico` de inyectar.lua
            if v is None:
                return "n"
            if isinstance(v, bool):
                return "T" if v else "F"
            if isinstance(v, (int, float)):
                return "d" + format(float(v), ".17g")
            if isinstance(v, str):
                return f"s{len(v.encode('utf-8'))}:" + v
            if isinstance(v, list) or (isinstance(v, dict) and not v):
                return "[" + ",".join(canonico(x) for x in v) + "]"
            return "{" + ",".join(canonico(k) + "=" + canonico(v[k]) for k in sorted(v, key=lambda k: k.encode("utf-8"))) + "}"

        def huella(v):
            return hashlib.md5(canonico(v).encode("utf-8")).hexdigest()

        guardia = (RAIZ / "despliegue/kong/inyectar.lua").read_text(encoding="utf-8")
        bloque = re.search(r"^local HUELLAS_GLOBALES = \{(.*?)^\}", guardia, re.M | re.S).group(1)
        esperadas = dict(re.findall(r'^\s*\["([a-z-]+)"\] = "([0-9a-f]{32})",', bloque, re.M))
        emitidas = {}
        for p in self.desplegado["plugins"]:
            if p["name"] == "cors":
                p = {**p, "config": {k: v for k, v in p["config"].items() if k != "origins"}}
            self.assertNotIn(p["name"], emitidas, "plugin global repetido")
            emitidas[p["name"]] = huella(p)
        self.assertEqual(emitidas, esperadas)
        self.assertEqual(re.search(r'^local HUELLA_REDIS = "([0-9a-f]{32})"', guardia, re.M).group(1), huella(gg.REDIS))
        camino = re.search(r'^local HTTP_PATH_SALUD = "([^"]*)"', guardia, re.M).group(1)
        self.assertTrue(self.local["upstreams"])
        for u in self.local["upstreams"]:
            self.assertEqual(u["healthchecks"]["active"]["http_path"], camino, u["name"])
            for t in u["targets"]:
                self.assertRegex(t["target"], r"^[\w.\-\[\]:]+$", u["name"])
        # Fuera de global, el generador no emite opentelemetry, y todo rate-limiting con redis usa gg.REDIS.
        for s in self.desplegado["services"]:
            for x in [s, *s["routes"]]:
                for p in x.get("plugins", []):
                    self.assertNotEqual(p["name"], "opentelemetry", x["name"])
                    if p["name"] == "rate-limiting":
                        self.assertFalse([k for k in p["config"] if k.startswith("redis_")], x["name"])
                        self.assertEqual(p["config"].get("redis", gg.REDIS), gg.REDIS, x["name"])
        # El caso que tiene que fallar: una huella de otel con otro traces_endpoint no es la esperada.
        otel = next(p for p in self.desplegado["plugins"] if p["name"] == "opentelemetry")
        cambiado = {**otel, "config": {**otel["config"], "traces_endpoint": "http://aportes.upstream:8080/qr/s%69mulador"}}
        self.assertNotEqual(huella(cambiado), esperadas["opentelemetry"])

    def test_la_prioridad_modelada_es_la_de_kong_3_9_1(self):
        # Valores de `require("kong.router.transform").get_priority(route)` en la imagen kong:3.9.1 (evidencia
        # H3.S2.M7.txt §R3.4). Fijan el modelo: el peso de match (methods, hosts, headers...) va por encima de
        # regex_priority; regex_priority se corre 19 bits en 32 (4096 -> casi la maxima, 8192 -> 0, -1 -> la maxima);
        # las partes se combinan con OR (headers_count << 20 se pisa con regex_priority << 19).
        referencia = [
            ({"paths": ["~/x"], "regex_priority": 400}, 2251800560271360),
            ({"paths": ["~/x"], "regex_priority": 410}, 2251800565514240),
            ({"paths": ["~/x"], "regex_priority": 100, "methods": ["POST"]}, 2251800939855872),
            ({"paths": ["~/x"], "regex_priority": 300, "methods": ["GET"]}, 2251801044713472),
            ({"paths": ["~/x"], "regex_priority": 0}, 2251800350556160),
            ({"paths": ["~/x"], "regex_priority": 4095}, 2251801960644608),
            ({"paths": ["~/x"], "regex_priority": 4096}, 18446744072098938880),
            ({"paths": ["~/x"], "regex_priority": 8192}, 2251800350556160),
            ({"paths": ["~/x"], "regex_priority": -1}, 18446744073709027328),
            ({"paths": ["/api/v1/qr"], "regex_priority": 999}, 536870922),
            ({"paths": ["~/x"], "hosts": ["a.b"], "regex_priority": 0}, 1155173305494274048),
            ({"paths": ["~/x"], "hosts": ["*.b"], "regex_priority": 0}, 2251800887427072),
            ({"paths": ["~/x"], "headers": {"x": ["1"], "y": ["2"]}, "regex_priority": 5}, 2251800890048512),
            ({"paths": ["~/x"], "headers": {"x": ["1"]}, "regex_priority": 0}, 2251800888475648),
            ({"methods": ["GET"]}, 536870912),
        ]
        for route, esperado in referencia:
            self.assertEqual(_prioridad_kong(route), esperado, route)
        # Y _ganadora la usa: una route con methods y regex_priority 0 le gana a la terminadora del borde (400), que es
        # justo lo que el modelo crudo de regex_priority decia al reves (Y4 de la ronda 2).
        config = {"services": [{"name": "aportes", "routes": [
                      {"name": "y4", "paths": ["~/api/v1(?<camino>/qr/s[i]mulador/.*)$"], "methods": ["POST"], "regex_priority": 0}]}],
                  "routes": [r for r in self.desplegado["routes"] if r["name"] == "gateway--simulador-fuera-de-produccion"]}
        url = gg.PREFIJO_PUBLICO + "/qr/simulador/pagos/U"
        self.assertEqual(self._ganadora(config, url, "POST")[1]["name"], "y4")
        self.assertEqual(self._ganadora(config, url, "GET")[1]["name"], "gateway--simulador-fuera-de-produccion")
        with self.assertRaises(AssertionError):  # sin metodo: la ganadora depende del metodo
            self._ganadora(config, url)

    def _urls_del_simulador(self):
        caminos = gg.caminos_del_simulador()
        self.assertGreaterEqual(len(caminos), 4)
        return [gg.PREFIJO_PUBLICO + _camino_ejemplo(c) for c in caminos]

    def test_produccion_no_tiene_ninguna_ruta_del_simulador(self):
        # Ninguna route de un service (las que reenvian) es del simulador, ni por nombre ni por camino.
        for s in self.desplegado["services"]:
            for r in s["routes"]:
                self.assertNotIn("simulador", r["name"], r["name"])
                for p in r["paths"]:
                    self.assertNotIn("simulador", p, r["name"])
        # Y cualquier camino del simulador (los del contrato y uno inventado) lo gana el bloqueo 404, sin service.
        for url in self._urls_del_simulador() + [gg.PREFIJO_PUBLICO + "/qr/simulador/cualquier/cosa"]:
            servicio, r = self._ganadora(self.desplegado, url)
            self.assertIsNone(servicio, (url, r["name"]))
            terminacion = _plugins(r)["request-termination"]
            self.assertEqual(terminacion["status_code"], 404, url)
        # El resto de /qr sigue llegando a aportes con jwt.
        servicio, r = self._ganadora(self.desplegado, gg.PREFIJO_PUBLICO + "/qr/ordenes")
        self.assertEqual(servicio, "aportes")
        self.assertIn("jwt", _plugins(r))

    def test_el_bloqueo_de_produccion_cubre_mayusculas_y_variantes_codificadas(self):
        # Ronda 5 (H3.S2.M6): el bloqueo no depende de como escriba el camino el cliente. `%73` y los demas
        # no reservados los decodifica Kong antes de rutear (probado contra Kong real, B7-bloqueo-produccion.txt).
        uuid = "00000000-0000-4000-8000-000000000000"
        for camino in (f"/qr/SIMULADOR/pagos/{uuid}", f"/qr/Simulador/pagos/{uuid}/aviso", "/QR/SIMULADOR",
                       f"/qr%2Fsimulador/pagos/{uuid}", f"/qr%2fsimulador/grupos/{uuid}/pagos",
                       f"/qr/simulador%2Fpagos%2F{uuid}", f"/qr/SIMULADOR%2fpagos/{uuid}", "/qr//simulador/x",
                       "/qr/simulador;x=1/pagos", "/qr/simulador.json", "/qr/simulador",
                       f"/qr/%2573imulador/pagos/{uuid}", f"/qr/%2553IMULADOR/pagos/{uuid}",
                       # REV-B5: `%2f` pegado a /api/v1 (daba 500) y recorrido de directorios que Kong no resuelve.
                       f"%2Fqr%2Fsimulador/pagos/{uuid}", f"%2fqr/simulador/pagos/{uuid}",
                       f"/qr/x/..;/simulador/pagos/{uuid}", f"/qr/x/%2e%2e;/simulador/pagos/{uuid}",
                       f"/qr/x/..%3B/simulador/pagos/{uuid}", f"/qr/x/..%2Fsimulador/pagos/{uuid}",
                       f"/qr/x%2F..%2Fsimulador/pagos/{uuid}", f"/qr/x%5C..%5Csimulador/pagos/{uuid}",
                       # REV-B5 §1 tal cual (sin sufijo) y 6 variantes propias de EJEC-B8.
                       "%2Fqr%2Fsimulador", "%2fqr/simulador",
                       f"/qr/x/..%5Csimulador/pagos/{uuid}", f"/qr/x/%2E%2E%2Fsimulador/pagos/{uuid}",
                       f"/qr/x/..;jsessionid=1/simulador/pagos/{uuid}", f"/grupos/..%2F..%2Fqr/simulador/pagos/{uuid}",
                       f"/qr/x%5c..%5csimulador/pagos/{uuid}", f"/qr/x/..%3bsimulador/pagos/{uuid}"):
            for url in (gg.PREFIJO_PUBLICO + camino, gg.PREFIJO_PUBLICO.upper() + camino):
                servicio, r = self._ganadora(self.desplegado, url)
                self.assertIsNone(servicio, (url, r["name"]))
                self.assertEqual(_plugins(r)["request-termination"]["status_code"], 404, url)
        # Lo que no es el simulador sigue en aportes: el bloqueo no se come el prefijo /qr.
        for camino in ("/qr/ordenes", "/qr/simuladores", f"/qr/ordenes/{uuid}"):
            servicio, _ = self._ganadora(self.desplegado, gg.PREFIJO_PUBLICO + camino)
            self.assertEqual(servicio, "aportes", camino)

    def test_las_routes_que_cortan_en_produccion_no_pasan_por_la_reescritura_global(self):
        # REV-B5: el request-transformer global reescribe el URI a `camino` antes que request-termination; con
        # `%2f` pegado a /api/v1, `camino` no empieza con `/` y Kong da 500. Cada route que corta lleva el suyo,
        # vacio, que reemplaza al global para esa route.
        cortan = [r for r in self.desplegado["routes"] if _plugins(r).get("request-termination", {}).get("status_code") == 404]
        self.assertEqual({r["name"] for r in cortan},
                         {"gateway--simulador-fuera-de-produccion", "gateway--separadores-codificados-fuera-de-produccion",
                          "gateway--verificacion-de-prueba-fuera-de-produccion",
                          "gateway--erp-pagar-factura-fuera-de-produccion", "gateway--erp-registrar-cobro-fuera-de-produccion"})
        for r in cortan:
            self.assertIn("request-transformer", _plugins(r), r["name"])
            self.assertEqual(_plugins(r)["request-transformer"], {}, r["name"])
        # Y el corte de separadores alcanza a cualquier servicio, no solo al simulador; lo legitimo sigue pasando.
        for camino in ("/grupos/x%2F..%2Fadmin", "/billetera;x/retiros", "/cuenta%5Cx", "/cuenta\\x", "/entregas/a%3Bb"):
            servicio, r = self._ganadora(self.desplegado, gg.PREFIJO_PUBLICO + camino)
            self.assertIsNone(servicio, camino)
            self.assertEqual(r["name"], "gateway--separadores-codificados-fuera-de-produccion", camino)
        for camino in ("/grupos/00000000-0000-4000-8000-000000000000/detalle", "/billetera/retiros", "/qr/ordenes"):
            servicio, _ = self._ganadora(self.desplegado, gg.PREFIJO_PUBLICO + camino)
            self.assertIsNotNone(servicio, camino)

    def test_ningun_despliegue_de_produccion_construye_kong_con_el_simulador(self):
        # H3.S2.M6, ronda 5: falla CERRADO. (1) El default del Dockerfile es el artefacto de produccion.
        dockerfile = (RAIZ / "despliegue/kong/Dockerfile").read_text(encoding="utf-8")
        default = re.search(r"^ARG CONFIG=(\S+)$", dockerfile, re.M)
        self.assertIsNotNone(default, "el Dockerfile de Kong tiene que declarar ARG CONFIG con default")
        self.assertEqual(default.group(1), gg.SALIDA_DESPLEGADO.name)
        # Ronda 7 (REV-B6, R6-4/R6-5): lo que termina en /opt/aportaya/kong.yml se lee de la ESTRUCTURA del
        # Dockerfile, no del primer ARG. Una etapa; un solo ARG CONFIG; nadie redefine CONFIG con ENV; un solo
        # escritor de /opt/aportaya/kong.yml y con ${CONFIG}; a /opt/aportaya solo entran los dos guiones de
        # arranque, por nombre; ningun RUN/ONBUILD toca la config. La CI ademas construye la imagen SIN argumentos y
        # compara lo que quedo adentro (construir_produccion.sh, paso 6k).
        instrucciones = _instrucciones_dockerfile(dockerfile)
        self.assertEqual([i for i, _ in instrucciones].count("FROM"), 1, "Kong se construye en una sola etapa")
        self.assertEqual(sum(1 for i, a in instrucciones if i == "ARG" and re.match(r"CONFIG\b", a)), 1,
                         "un solo ARG CONFIG")
        workdir, escritores = "/", []
        for instruccion, args in instrucciones:
            self.assertNotIn(instruccion, ("ONBUILD",), args)
            if instruccion == "ENV":
                self.assertIsNone(re.search(r"(?:^|\s)CONFIG[=\s]", args), ("ENV redefine CONFIG", args))
            if instruccion == "WORKDIR":
                workdir = args if args.startswith("/") else workdir.rstrip("/") + "/" + args
            if instruccion == "RUN":
                self.assertIsNone(re.search(r"kong[^/\s]*\.ya?ml|/opt/aportaya|CONFIG|simulador", args), ("RUN", args))
            if instruccion in ("COPY", "ADD"):
                partes = [p for p in shlex.split(args) if not p.startswith("--chown=") and not p.startswith("--chmod=")]
                self.assertFalse(any(p.startswith("--") for p in partes), (instruccion, args, "sin --from ni --link"))
                *fuentes, destino = partes
                destino = destino if destino.startswith("/") else workdir.rstrip("/") + "/" + destino
                if destino.rstrip("/") == "/opt/aportaya/kong.yml":
                    escritores.append((instruccion, fuentes))
                elif destino.rstrip("/").rstrip(".").rstrip("/") in ("/opt/aportaya", "/opt", ""):
                    # salud.sh (H3.S4.M7): el healthcheck del proxy; no lee ni lleva config, y construir_produccion.sh lo compara.
                    self.assertTrue(set(fuentes) <= {"inyectar.lua", "arrancar.sh", "rutas-solo-test.yml", "salud.sh"},
                                    (instruccion, args))
                else:
                    self.assertFalse(destino.startswith("/opt/aportaya"), (instruccion, args))
        self.assertEqual(escritores, [("COPY", ["${CONFIG}"])], "un solo COPY ${CONFIG} a /opt/aportaya/kong.yml")
        arranque = (RAIZ / "despliegue/kong/arrancar.sh").read_text(encoding="utf-8")
        self.assertRegex(arranque, r"(?m)^BASE=/opt/aportaya/kong\.yml$")
        self.assertRegex(dockerfile, r'(?m)^ENTRYPOINT \["/opt/aportaya/arrancar\.sh"\]$')
        # (2) Ese artefacto no reenvia nada del simulador (ninguna route de un service lo menciona).
        desplegado = gg.yaml.safe_load((RAIZ / "despliegue/kong" / default.group(1)).read_text(encoding="utf-8"))
        for s in desplegado["services"]:
            for r in s["routes"]:
                self.assertFalse(any("simulador" in p.lower() for p in r["paths"]), r["name"])
        # (3) Cada construccion de la imagen en el repo: TEST y local pasan su CONFIG de forma explicita;
        # cualquier otra etiqueta (produccion) solo con kong.desplegado.yml o el default.
        permitida = {"test": "kong.test.yml", "local": "kong.yml"}
        builds = _construcciones_de_kong()
        self.assertGreaterEqual(len(builds), 4, builds)
        etiquetas = set()
        for origen, etiqueta, config in builds:
            self.assertNotEqual(etiqueta, "SIN-CLASIFICAR", (origen, config))
            etiquetas.add(etiqueta)
            if etiqueta in permitida:
                self.assertEqual(config, permitida[etiqueta], (origen, etiqueta, "TEST/local: CONFIG explicita"))
            else:
                self.assertIn(config, (None, gg.SALIDA_DESPLEGADO.name), (origen, etiqueta, "produccion"))
        # (4) La imagen que referencia el manifiesto de produccion (aportaya/kong:${VERSION}) tiene quien la
        # construya con el artefacto de produccion: construir_produccion.sh.
        self.assertTrue(any(e not in permitida for e in etiquetas), ("nadie construye la imagen de produccion", builds))
        manifiesto = (RAIZ / "scripts/generar_k8s.py").read_text(encoding="utf-8")
        self.assertIn("${{VERSION}}", manifiesto)

    def test_test_y_local_tienen_el_simulador_con_jwt(self):
        for config in (self.local, self.test):
            nombres = {r["name"] for s in config["services"] for r in s["routes"]}
            self.assertNotIn("gateway--simulador-fuera-de-produccion", {r["name"] for r in config["routes"]})
            for url in self._urls_del_simulador():
                servicio, r = self._ganadora(config, url)
                self.assertEqual(servicio, "aportes", url)
                self.assertIn("--simulador--", r["name"], url)
                self.assertIn("jwt", _plugins(r), url)
            self.assertTrue(any("--simulador--" in n for n in nombres))

    # --- H3.S2.M7: toda ruta solo-TEST (no solo el simulador) queda fuera del borde de produccion ---------------
    def test_produccion_corta_cada_ruta_solo_test_y_test_la_reenvia(self):
        self.assertGreaterEqual({r["nombre"] for r in gg.RUTAS_SOLO_TEST}, {"simulador", "verificacion-de-prueba",
                                                                        "erp-pagar-factura", "erp-registrar-cobro"})
        uuid = "00000000-0000-4000-8000-000000000000"
        for ruta in gg.RUTAS_SOLO_TEST:
            camino = _camino_ejemplo(ruta["camino"])
            ultimo = camino.rsplit("/", 1)
            variantes = [camino, camino + "/", camino + "/x", camino.upper(), camino.replace("/", "//", 1),
                         camino + ".json", camino + ";x=1", camino.replace("/", "%2F"),
                         # `%2576` = `v` doblemente codificada en el ultimo segmento (Kong no decodifica `%25`).
                         ultimo[0] + "/%25" + format(ord(ultimo[1][0]), "x") + ultimo[1][1:]]
            for v in variantes:
                servicio, r = self._ganadora(self.desplegado, gg.PREFIJO_PUBLICO + v)
                self.assertIsNone(servicio, (v, r["name"]))
                self.assertEqual(_plugins(r)["request-termination"]["status_code"], 404, v)
            # Ninguna route que reenvia la nombra en produccion (el chequeo de texto de la guardia).
            for s in self.desplegado["services"]:
                for r in s["routes"]:
                    self.assertNotIn(ruta["marca"], gg.yaml.safe_dump(r).lower(), (ruta["nombre"], r["name"]))
            # En local y test la ruta llega a su servicio, con jwt.
            for config in (self.local, self.test):
                servicio, r = self._ganadora(config, gg.PREFIJO_PUBLICO + camino)
                self.assertEqual(servicio, ruta["servicio"], (ruta["nombre"], r["name"]))
                self.assertIn("jwt", _plugins(r), r["name"])
        # Lo vecino de entregas sigue llegando: el bloqueo no se come /cuentas-bancarias.
        for camino in ("/cuentas-bancarias", "/cuentas-bancarias/mia", f"/cuentas-bancarias/{uuid}",
                       f"/cuentas-bancarias/{uuid}/verificacion-de-pruebas", f"/cuentas-bancarias/{uuid}/verificacion"):
            servicio, _ = self._ganadora(self.desplegado, gg.PREFIJO_PUBLICO + camino)
            self.assertEqual(servicio, "entregas", camino)
        # Lo vecino del ERP tambien: se cierran pagar y cobrar, no consultar, registrar ni aprobar.
        for camino in ("/erp/facturas-de-proveedor", f"/erp/facturas-de-proveedor/{uuid}/aprobacion", "/erp/cuentas-por-cobrar",
                       f"/erp/cuentas-por-cobrar/{uuid}", "/erp/presupuestos"):
            servicio, _ = self._ganadora(self.desplegado, gg.PREFIJO_PUBLICO + camino)
            self.assertEqual(servicio, "erp", camino)

    def test_una_ruta_solo_test_que_el_contrato_no_declara_no_se_genera(self):
        original = gg.RUTAS_SOLO_TEST
        try:
            gg.RUTAS_SOLO_TEST = original + [{"nombre": "x", "servicio": "entregas", "camino": "/no-existe-de-prueba",
                                              "marca": "no-existe", "sondas": []}]
            with self.assertRaises(SystemExit):
                gg.configuracion("produccion")
        finally:
            gg.RUTAS_SOLO_TEST = original

    def test_el_simulador_sale_del_contrato_de_aportes(self):
        caminos = gg.caminos_del_simulador()
        for esperado in ("/qr/simulador/pagos/{pagoId}", "/qr/simulador/pagos/{pagoId}/aviso",
                         "/qr/simulador/grupos/{grupoId}/pagos", "/qr/simulador/grupos/{grupoId}/avisos-de-pago"):
            self.assertIn(esperado, caminos)

    # --- X-Request-Id (control de la tanda 2, antes en nginx/aportaya.conf) ------------------------
    def test_x_request_id_se_valida_antes_de_correlation_id_en_los_tres_perfiles(self):
        for config in (self.local, self.test, self.desplegado):
            nombres = [p["name"] for p in config["plugins"]]
            self.assertIn("pre-function", nombres)
            self.assertIn("correlation-id", nombres)
            pre = next(p for p in config["plugins"] if p["name"] == "pre-function")["config"]
            self.assertEqual(pre["access"], [gg.VALIDAR_X_REQUEST_ID])
            corr = next(p for p in config["plugins"] if p["name"] == "correlation-id")["config"]
            self.assertEqual(corr, {"header_name": "X-Request-Id", "generator": "uuid", "echo_downstream": True})

    def test_el_patron_lua_acepta_uuid_y_32_hex_y_nada_mas(self):
        # Traduce los dos patrones Lua del pre-function a regex de Python y los ejercita en tres niveles.
        patrones = re.findall(r'#v == (\d+) and v:match\("(\^[^"]+\$)"\)', gg.VALIDAR_X_REQUEST_ID)
        self.assertEqual([int(n) for n, _ in patrones], [36, 32])
        regexes = [(int(n), re.compile(p.replace("%x", "[0-9a-fA-F]").replace("%-", "-"))) for n, p in patrones]

        def acepta(v):
            return any(len(v) == n and r.match(v) for n, r in regexes)
        for valido in ("0b1c2d3e-0000-4000-8000-00000000beef", "0B1C2D3E-0000-4000-8000-00000000BEEF",
                       "0b1c2d3e00004000800000000000beef"):
            self.assertTrue(acepta(valido), valido)
        for invalido in ("", "abc", "<script>alert(1)</script>", "0b1c2d3e-0000-4000-8000-00000000beef\nX: 1",
                         "0b1c2d3e-0000-4000-8000-00000000beeg", "0b1c2d3e00004000800000000000beef0",
                         "a" * 5000, "' OR 1=1 --", "0b1c2d3e_0000_4000_8000_00000000beef"):
            self.assertFalse(acepta(invalido), invalido[:40])

    def test_la_app_nueva_y_el_borde_dicen_el_mismo_contrato(self):
        """Si uno se sube sin el otro, o nadie ve el aviso de actualizar, o lo ve quien ya actualizo."""
        dart = (gg.RAIZ / "apps/movil/lib/dominio/verificacion_contrato.dart").read_text(encoding="utf-8")
        compilada = re.search(r"versionDeContratoCompilada = '([^']+)'", dart).group(1)
        for config in (self.local, self.test, self.desplegado):
            ruta = next(r for r in config["routes"] if r["name"] == "gateway--version")
            self.assertEqual(json.loads(ruta["plugins"][0]["config"]["body"])["contrato"], compilada)

    def test_el_borde_espera_al_extracto_mas_de_lo_que_tarda_el_servidor(self):
        """CU-15: el servidor arma el PDF en hasta 60 s; un corte antes es un error de algo que se iba a entregar."""
        for config in (self.local, self.test, self.desplegado):
            codigo = _plugins(_rutas(config)["nucleo-financiero--extractos"][1])["pre-function"]["access"]
            # Reemplaza a la global en esta route: tiene que seguir validando el X-Request-Id.
            self.assertEqual(codigo[0], gg.VALIDAR_X_REQUEST_ID)
            espera = int(re.search(r"set_timeouts\(\d+, \d+, (\d+)\)", codigo[1]).group(1))
            self.assertGreater(espera, 60000)

    def test_es_deterministico(self):
        self.assertEqual(gg.emitir("local"), gg.emitir("local"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
