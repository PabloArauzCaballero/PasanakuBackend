#!/usr/bin/env python3
"""
Pruebas del generador de la configuracion de Kong (ADR-060).

    python3 -I scripts/test_generar_gateway.py      (desde la raiz del repo)

Sin dobles: corren contra el modelo, los contratos OpenAPI y el codigo real de servicios/,
que es lo que la entrada publica tiene que reflejar. La validacion de Kong
(`kong config parse`) y el comportamiento (401/429/balanceo) se ejercitan aparte, contra
Kong de verdad (evidencia H3.S2.* y H3.S3.*).
"""

import pathlib
import re
import shlex
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import generar_gateway as gg  # noqa: E402
from modelo import PREFIJOS, REPLICAS_GATEWAY, RUTAS_SENSIBLES  # noqa: E402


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


RAIZ = pathlib.Path(__file__).resolve().parent.parent
_FUENTES_DE_DESPLIEGUE = ("despliegue", "scripts", ".github/workflows", "docker-compose.coolify.yml", "docker-compose.yml")


def _etiqueta(imagen):
    """`aportaya/kong:<x>` -> `<x>`; cualquier otra cosa (una variable, sin -t) se trata como produccion."""
    if not imagen:
        return "?"
    return imagen.split("aportaya/kong:", 1)[1] if "aportaya/kong:" in imagen else imagen


def _docker_build(linea):
    """(etiqueta, CONFIG o None) de una linea con `docker build`, con cualquier orden y forma de las opciones
    (`--build-arg CONFIG=x`, `--build-arg=CONFIG=x`, `-t x`, `--tag x`, `--tag=x`, `-tx`)."""
    try:
        tokens = shlex.split(linea, comments=False, posix=True)
    except ValueError:
        tokens = [t.strip("\"'") for t in linea.split()]
    config = etiqueta = None
    i = 0
    while i < len(tokens):
        t, siguiente = tokens[i], tokens[i + 1] if i + 1 < len(tokens) else None
        valor_arg = None
        if t == "--build-arg" and siguiente is not None:
            valor_arg, i = siguiente, i + 1
        elif t.startswith("--build-arg="):
            valor_arg = t.split("=", 1)[1]
        elif t in ("-t", "--tag") and siguiente is not None:
            etiqueta, i = siguiente, i + 1
        elif t.startswith("--tag="):
            etiqueta = t.split("=", 1)[1]
        elif t.startswith("-t") and not t.startswith("--") and len(t) > 2:
            etiqueta = t[2:]
        if valor_arg is not None and valor_arg.startswith("CONFIG="):
            config = valor_arg.split("=", 1)[1]
        elif valor_arg == "CONFIG":
            # `--build-arg CONFIG` sin valor toma el del entorno: no se sabe cual es, nunca cuenta como produccion.
            config = "<del entorno>"
        i += 1
    return _etiqueta(etiqueta), config


def _builds_de_compose(datos):
    """(etiqueta, CONFIG o None) de cada `build:` cuyo contexto es la carpeta de Kong, en cualquier lugar del YAML y
    con cualquier orden de claves; `args` como mapa o como lista `CONFIG=x`; `build: ../kong` abreviado."""
    encontrados = []
    if isinstance(datos, dict):
        build = datos.get("build")
        contexto = build if isinstance(build, str) else (build or {}).get("context") if isinstance(build, dict) else None
        dockerfile = build.get("dockerfile") if isinstance(build, dict) else None
        de_kong = isinstance(contexto, str) and contexto.rstrip("/").endswith("kong")
        # Otro contexto con el Dockerfile de Kong (`context: .` + `dockerfile: despliegue/kong/Dockerfile`).
        de_kong = de_kong or (isinstance(dockerfile, str) and "kong/" in dockerfile.replace("\\", "/"))
        if de_kong:
            args = build.get("args") if isinstance(build, dict) else None
            config = None
            if isinstance(args, dict):
                config = args.get("CONFIG")
            elif isinstance(args, list):
                config = next((a.split("=", 1)[1] if "=" in a else "<del entorno>"
                               for a in args if isinstance(a, str) and a.split("=", 1)[0] == "CONFIG"), None)
            encontrados.append((_etiqueta(datos.get("image")), config))
        for v in datos.values():
            encontrados += _builds_de_compose(v)
    elif isinstance(datos, list):
        for v in datos:
            encontrados += _builds_de_compose(v)
    return encontrados


_CONTEXTO_KONG = re.compile(r"^\s*-?\s*(?:context|build):\s*['\"]?\S*kong/?['\"]?\s*$", re.M)
_DOCKERFILE_KONG = re.compile(r"^\s*-?\s*dockerfile:\s*['\"]?\S*kong/\S*['\"]?\s*$", re.M)


def _construcciones_de_kong():
    """(archivo, etiqueta, CONFIG o None) de cada `docker build` de Kong y cada `build:` de compose con contexto en
    la carpeta de Kong. Comentarios incluidos: son los comandos que la gente copia. Una `build:` de Kong que el YAML
    no deja clasificar (archivo que no parsea, o mas apariciones en el texto que builds leidas) sale como
    `SIN-CLASIFICAR` y hace fallar el test."""
    archivos = []
    for fuente in _FUENTES_DE_DESPLIEGUE:
        ruta = RAIZ / fuente
        if ruta.is_file():
            archivos.append(ruta)
        elif ruta.is_dir():
            archivos += [a for a in sorted(ruta.rglob("*")) if a.is_file() and a.suffix in (".sh", ".py", ".yml", ".yaml", ".md", "")]
    builds = []
    for archivo in archivos:
        if archivo.name == "test_generar_gateway.py":
            continue
        texto = archivo.read_text(encoding="utf-8", errors="replace")
        origen = str(archivo.relative_to(RAIZ))
        de_kong = "despliegue/kong" in origen
        # Une las continuaciones de linea (`\` al final, con o sin `#` de comentario en la siguiente).
        for linea in re.sub(r"\\\n\s*#?\s*", " ", texto).splitlines():
            if re.search(r"docker\s+(?:buildx\s+)?build\b", linea) and ("despliegue/kong" in linea or de_kong):
                builds.append((origen, *_docker_build(linea[linea.index("docker"):])))
        if archivo.suffix in (".yml", ".yaml"):
            apariciones = len(_CONTEXTO_KONG.findall(texto))
            try:
                leidas = _builds_de_compose(gg.yaml.safe_load(texto))
            except gg.yaml.YAMLError:
                leidas = []
                # Sin YAML legible, un `dockerfile:` de Kong tambien es una build que nadie clasifico.
                apariciones += len(_DOCKERFILE_KONG.findall(texto))
            builds += [(origen, etiqueta, config) for etiqueta, config in leidas]
            if apariciones > len(leidas):
                builds.append((origen, "SIN-CLASIFICAR", f"{apariciones} apariciones, {len(leidas)} leidas"))
    return builds


class GenerarGatewayTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.local = gg.configuracion("local")
        cls.test = gg.configuracion("test")
        cls.desplegado = gg.configuracion("produccion")
        cls.rutas = _rutas(cls.local)

    def test_una_route_por_prefijo_real_y_nada_mas(self):
        generales = {(s, r["paths"][0]) for s, r in self.rutas.values()
                     if "--publico--" not in r["name"] and "--simulador--" not in r["name"]}
        esperadas = {
            (gg.anfitrion(svc), gg._regex_prefijo(p))
            for svc, prefijos in PREFIJOS.items()
            for p in set(prefijos) | set(RUTAS_SENSIBLES.get(svc, []))
        }
        self.assertEqual(generales, esperadas)

    def test_un_service_y_un_upstream_por_servicio(self):
        self.assertEqual(sorted(s["name"] for s in self.local["services"]), sorted(gg.anfitrion(s) for s in PREFIJOS))
        for s in self.local["services"]:
            self.assertEqual(s["host"], f"{s['name']}.upstream")
        self.assertEqual(sorted(u["name"] for u in self.local["upstreams"]),
                         sorted(f"{gg.anfitrion(s)}.upstream" for s in PREFIJOS))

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
            if "--publico--" in nombre:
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
        documentos = publicas["identidad--publico--subirdocumento"]
        self.assertEqual(_camino(documentos, "/api/v1/usuarios/abc/documentos"), "/usuarios/abc/documentos")
        self.assertIsNone(_camino(documentos, "/api/v1/usuarios/a/b/documentos"))
        for nombre, r in publicas.items():
            self.assertNotIn("jwt", _plugins(r), nombre)
            self.assertGreater(r["regex_priority"], gg.PRIORIDAD_SENSIBLE, nombre)
        # El JWKS es @Publico pero no sale por /api/v1.
        self.assertFalse(any("jwks" in n for n in publicas))

    def test_rate_limit_en_toda_route_bajo_rutas_sensibles(self):
        for nombre, (servicio, r) in self.rutas.items():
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

    def test_el_sub_prefijo_sensible_gana_al_prefijo(self):
        _, retiros = self.rutas["nucleo-financiero--billetera-retiros"]
        _, billetera = self.rutas["nucleo-financiero--billetera"]
        self.assertGreater(retiros["regex_priority"], billetera["regex_priority"])

    def test_replicas_solo_en_local(self):
        targets = {u["name"]: [t["target"] for t in u["targets"]] for u in self.local["upstreams"]}
        self.assertEqual(targets["aportes.upstream"], ["aportes:8080", "aportes-2:8080"][: REPLICAS_GATEWAY["aportes"]])
        self.assertEqual(targets["grupos.upstream"], ["grupos:8080"])
        for config in (self.test, self.desplegado):
            for u in config["upstreams"]:
                self.assertEqual(len(u["targets"]), 1, u["name"])

    def test_upstreams_con_salud_activa_y_pasiva(self):
        for u in self.local["upstreams"]:
            # round-robin: least-connections de Kong 3.9.1 da 500 en el failover (ADR-060 §9).
            self.assertEqual(u["algorithm"], "round-robin")
            activa = u["healthchecks"]["active"]
            self.assertEqual(activa["http_path"], "/actuator/health/readiness")
            self.assertGreater(activa["healthy"]["interval"], 0)
            self.assertGreater(activa["unhealthy"]["interval"], 0)
            self.assertEqual(u["healthchecks"]["passive"]["unhealthy"]["tcp_failures"], 1)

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
    def _ganadora(self, config, url):
        """La route que Kong elige para `url`: entre las que matchean, la de mayor regex_priority."""
        candidatas = [(s["name"], r) for s in config["services"] for r in s["routes"]]
        candidatas += [(None, r) for r in config["routes"]]
        matchean = [(svc, r) for svc, r in candidatas if _camino(r, url) is not None]
        self.assertTrue(matchean, url)
        mejor = max(r["regex_priority"] for _, r in matchean)
        ganadoras = [(svc, r) for svc, r in matchean if r["regex_priority"] == mejor]
        self.assertEqual(len(ganadoras), 1, (url, [r["name"] for _, r in ganadoras]))
        return ganadoras[0]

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
                         {"gateway--simulador-fuera-de-produccion", "gateway--separadores-codificados-fuera-de-produccion"})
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

    def test_es_deterministico(self):
        self.assertEqual(gg.emitir("local"), gg.emitir("local"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
