#!/usr/bin/env python3
"""Genera la configuracion declarativa de Kong (DB-less) desde el modelo y el codigo.

ADR-060: la entrada publica es Kong Gateway OSS 3.9.1 en modo DB-less. Su configuracion
se GENERA, no se escribe a mano, por la misma razon que el compose (ADR-025): un prefijo
nuevo en el modelo tiene que aparecer solo en la entrada publica, y cuarenta bloques
copiados a mano divergen en cuanto alguien toca uno.

    python3 scripts/generar_gateway.py            # escribe las tres salidas
    python3 scripts/generar_gateway.py --verificar  # falla si lo versionado esta desactualizado

Lee
    scripts/modelo.py -> PREFIJOS, RUTAS_SENSIBLES, REPLICAS_GATEWAY
    despliegue/kong/rutas-solo-test.yml       las rutas que solo existen en local/test (H3.S2.M7)
    servicios/*/src/main/java/**/*.java       los metodos anotados `@Publico`
    servicios/*/src/main/resources/openapi/*.yaml  el operationId de cada uno (metodo + camino)
Escribe
    despliegue/kong/kong.yml              maquina de desarrollo (replicas de REPLICAS_GATEWAY), con simulador
    despliegue/kong/kong.test.yml         TEST (una replica por servicio), con las rutas de la pasarela simulada
    despliegue/kong/kong.desplegado.yml   PRODUCCION (una replica por servicio): SIN rutas solo-TEST; cada una
                                          (`/qr/simulador/**`, ...) la corta Kong con 404 (H3.S2.M6, H3.S2.M7)
    postman/kong/humo-kong.postman_collection.json  humo de la entrada publica (H3.S4.M2)

Lo que NO esta en estos archivos, a proposito (ADR-060 §5 y §8): la clave publica de
`identidad` y los origenes de CORS del entorno desplegado. Los pone la imagen al arrancar
(despliegue/kong/inyectar.lua) desde `JWKS_URI` y `APORTAYA_CORS_ORIGENES`. Una clave en
el repo seria la de un solo entorno y se pudriria en la primera rotacion.

Toda opcion se verifico contra el schema del tag 3.9.1 (evidencia/H3.fuentes-kong-3.9.1.txt).
"""

import argparse
import re
import sys
from pathlib import Path

import yaml

from modelo import (AVISOS_DE_PASARELA, LIMITE_DE_AVISOS, LIMITES_POR_IP, PREFIJOS, REPLICAS_GATEWAY, RUTAS_SENSIBLES,
                    TOPE_DE_AVISO_KB)

RAIZ = Path(__file__).resolve().parent.parent
SERVICIOS = RAIZ / "servicios"
SALIDA_LOCAL = RAIZ / "despliegue/kong/kong.yml"
SALIDA_TEST = RAIZ / "despliegue/kong/kong.test.yml"
SALIDA_DESPLEGADO = RAIZ / "despliegue/kong/kong.desplegado.yml"
# Una salida por perfil. `local` y `test` llevan la pasarela simulada; `produccion` no (H3.S2.M6).
SALIDAS = (("local", SALIDA_LOCAL), ("test", SALIDA_TEST), ("produccion", SALIDA_DESPLEGADO))
ENTORNOS_CON_SIMULADOR = ("local", "test")
SALIDA_HUMO = RAIZ / "postman/kong/humo-kong.postman_collection.json"

# El contrato declara `/api/v1` y el servicio sirve en la raiz. Cada route captura en
# `camino` lo que va despues de `/api/v1` y el `request-transformer` global reescribe el
# URI a esa captura: es el `StripPrefix=2` de antes. No se usa `strip_path` con
# lookahead `(?=/|$)` porque el router de Kong 3.9 lo rechaza al arrancar
# («look-around ... is not supported», probado).
PREFIJO_PUBLICO = "/api/v1"

# El nombre del servicio en el modelo no siempre es el del contenedor: el DNS de la red
# de Docker usa el nombre del directorio de `servicios/`.
ANFITRION = {"nucleo_financiero": "nucleo-financiero"}
PUERTO = 8080

# Prioridades de regex (regex_priority): la mas especifica gana. Las publicas son un
# metodo + un camino exacto; las sensibles, un sub-prefijo (`/billetera/retiros`).
PRIORIDAD_PUBLICA = 300
PRIORIDAD_SENSIBLE = 200
PRIORIDAD_GENERAL = 100
# H4.S3.M4 (kyc sale de identidad): un prefijo de un servicio que vive DEBAJO del prefijo de otro
# (`/usuarios/{usuarioId}/documentos` de kyc bajo `/usuarios` de identidad) es su propia route y tiene que
# ganarle al general. Queda por encima del sub-prefijo sensible (200) y por debajo de las publicas (300), que
# son un metodo + un camino exacto sacados del contrato de su propio dueno. Kong ordena las routes con regex
# por `regex_priority` (mayor primero) y en `traditional_compatible` NO desempata por `created_at`
# (https://developer.konghq.com/gateway/routing/traditional/): dos routes que matchean con la misma
# prioridad son un defecto, y test_generar_gateway.py lo comprueba camino por camino.
PRIORIDAD_ANIDADA = 250

# H3.S2.M6 · la pasarela simulada de aportes (EJEC-18, CU-100) solo existe fuera de produccion: el
# controlador es @Profile({"local","test"}) y su contrato dice «en cualquier otro entorno la ruta no
# esta mapeada (404, fail-closed)». En `local` y `test` cada camino `/qr/simulador/...` de aportes.yaml
# es su propia route (con `jwt`). En `produccion` no hay ninguna route que la reenvie: como el prefijo
# `/qr` la alcanzaria y el router de Kong 3.9 no admite look-around para excluirla, una route sin
# service con `request-termination` 404 y la prioridad mas alta la corta en el borde (defensa en
# profundidad: el servicio tambien da 404).
#
# H3.S2.M7 · la pasarela simulada no es la unica ruta solo-TEST (#591 sumo la verificacion de cuenta de prueba de
# entregas). La lista vive en UN lugar, despliegue/kong/rutas-solo-test.yml, que leen este generador (una route de
# bloqueo por ruta en produccion) y la guardia de arranque de la imagen (inyectar.lua).
RUTAS_SOLO_TEST_ARCHIVO = RAIZ / "despliegue/kong/rutas-solo-test.yml"
RUTAS_SOLO_TEST = yaml.safe_load(RUTAS_SOLO_TEST_ARCHIVO.read_text(encoding="utf-8"))["rutas"]
_SIMULADOR = next(r for r in RUTAS_SOLO_TEST if r["nombre"] == "simulador")
SIMULADOR_SERVICIO = _SIMULADOR["servicio"]
SIMULADOR_PREFIJO = _SIMULADOR["camino"]
PRIORIDAD_SIMULADOR = 150
PRIORIDAD_BLOQUEO = 400
# Produccion: un path con separador codificado (`%2F`, `%5C`), `;` o `%3B` no llega a ningun servicio
# (H3.S2.M6, ronda 6). Kong no los decodifica ni resuelve `..;` o `..%2F`, asi que un bloqueo anclado a un
# camino no los ve (REV-B5: `/qr/x%2F..%2Fsimulador` llegaba a aportes). Spring los rechaza igual
# (StrictHttpFirewall): ninguna peticion legitima los usa. Gana a todo, incluido el bloqueo del simulador.
PRIORIDAD_SEPARADORES = 410
# `\\`: Kong decodifica `%5C` (no es reservado en RFC 3986) antes de rutear; el router ve la barra invertida
# literal aunque al upstream le llegue `%5C` (observado contra Kong 3.9.1 real, ronda 6).
SEPARADORES_CODIFICADOS = ("%2f", "%5c", "\\", ";", "%3b")

# Ola 3 · L2 (H3.S2.M6, ADR-071): el canal en vivo del chat. El navegador no puede poner `Authorization` en un
# WebSocket y la URL no lleva credenciales (regla 90.2.2), asi que el handshake NO pasa por el plugin `jwt`: el
# servicio lo autentica con el boleto de un uso del primer marco (emitido con JWT por /conversaciones/tiempo-real/
# boletos, que sigue bajo `jwt`). Es una route EXACTA, solo GET (el Upgrade), con su propio limite por IP para que
# una app que reconecta en bucle no tumbe el servicio. Kong OSS 3.9 hace pasar el Upgrade por una route `http`: no
# se usan `protocols: [ws, wss]`, que son de Enterprise (el CI corre `kong config parse`).
RUTAS_EN_VIVO = {"conversaciones": ["/conversaciones/tiempo-real"]}
LIMITE_EN_VIVO_POR_MINUTO = 60
# El socket manda ping cada 25 s (tiempo-real-v1.md): con 15 s Kong cortaria un canal sano entre dos latidos.
TIMEOUT_EN_VIVO_MS = 75000

# ADR-050 + CA de H3.S2.M2: el request 11 en el mismo segundo recibe 429. Ventana fija
# de 1 s. Redis compartido: cuenta igual en todas las replicas de Kong.
LIMITE_SENSIBLE_POR_SEGUNDO = 10
# El `limit_req 100r/s` que hacia NGINX, por IP y por nodo.
LIMITE_GLOBAL_POR_SEGUNDO = 100
# `aportaya-redis` es el container_name en local (base.yml) y en TEST (/opt/aportaya).
REDIS = {"host": "aportaya-redis", "port": 6379, "timeout": 1000}

# ADR-060 §9: balanceo y salud. round-robin, NO least-connections: en Kong 3.9.1 el balanceador
# least-connections revienta en la fase balancer (`binaryheap.lua:119: attempt to compare nil with
# number`) cuando una replica sale del DNS con reintentos en curso, y el cliente recibe 500
# (REV-B2 §6.3: 5 de 8 corridas con 5xx; round-robin 0 en 5). Evidencia: H3.S3.M3.txt § Ronda 3.
ALGORITMO = "round-robin"
SALUD = {
    "active": {
        "type": "http",
        "http_path": "/actuator/health/readiness",
        "timeout": 2,
        "concurrency": 10,
        "healthy": {"interval": 5, "successes": 2, "http_statuses": [200]},
        "unhealthy": {
            "interval": 2,
            "http_failures": 2,
            "tcp_failures": 2,
            "timeouts": 2,
            "http_statuses": [429, 404, 500, 501, 502, 503, 504, 505],
        },
    },
    # Pasivo: UN fallo de TCP (connect rechazado o vencido) saca a la replica, para que el
    # reintento no vuelva a elegirla tras un `docker stop` real (evidencia H3.S3.M3). El activo
    # la devuelve cuando /actuator/health/readiness vuelve a dar 200. Un 5xx que CONTESTA el servicio no cuenta
    # (`http_failures: 0`): suele ser una dependencia suya.
    "passive": {
        "type": "http",
        "healthy": {"successes": 5},
        "unhealthy": {
            "http_failures": 0,
            "tcp_failures": 1,
            "timeouts": 3,
            "http_statuses": [500, 502, 503, 504],
        },
    },
}

# Control de seguridad de la tanda 2 (M-03 S2, antes en despliegue/nginx/aportaya.conf como
# `map $http_x_request_id $traza_entrante`): el X-Request-Id del cliente se conserva SOLO si es un
# UUID (8-4-4-4-12 hex) o 32 hex; cualquier otra cosa (vacia, larga, con otros caracteres, o la
# cabecera repetida) se BORRA antes de que corra `correlation-id`, que entonces genera un UUID propio
# y lo manda al upstream y a la respuesta (echo_downstream). Un valor arbitrario del cliente no puede
# llegar a un UUID.fromString del servicio ni volver reflejado como trazaId.
# `pre-function` (OSS, PRIORITY 1000000) corre antes que `correlation-id` (PRIORITY 100001) en la
# fase access; el sandbox por defecto (`untrusted_lua = sandbox`) expone `kong` y `string`
# (kong/plugins/pre-function/_handler.lua y kong/tools/kong-lua-sandbox.lua del tag 3.9.1).
HEX = "%x"
VALIDAR_X_REQUEST_ID = (
    'local v = kong.request.get_headers()["x-request-id"]\n'
    "if v == nil then return end\n"
    'if type(v) == "string" and ((#v == 36 and v:match("^' + HEX * 8 + "%-" + HEX * 4 + "%-" + HEX * 4
    + "%-" + HEX * 4 + "%-" + HEX * 12 + '$")) or (#v == 32 and v:match("^' + HEX * 32 + '$"))) then return end\n'
    'kong.service.request.clear_header("X-Request-Id")'
)

# H3.S2.M8 (decision de Pablo, 2026-12-04: «contrato de la casa»): los errores que GENERA el borde (502, 503 y 504:
# upstream caido, colgado o sin replicas sanas) salen con la forma de ErrorApi de comun-web
# ({codigo, mensaje, trazaId}, sin detalle interno), no con el cuerpo de Kong
# (`{"message":"failure to get a peer from the ring-balancer"}`). Codigos estables, documentados en ADR-060 §13.
# Por que no `error_template_json` (KONG_ERROR_TEMPLATE_JSON): en 3.9.1 es UNA plantilla para todo error de Kong
# (400, 404, 500, 502, 503, 504...) con hasta dos `%s`, el mensaje de Kong y SU request ID (kong.conf.default
# l. 237-244; kong/tools/http.lua get_error_template; kong/error_handlers.lua), no el X-Request-Id que propaga
# correlation-id: no puede dar un codigo por estado ni el trazaId de la casa.
# Mecanismo: `post-function` global (OSS, PRIORITY -1000: corre despues de correlation-id, que ya puso X-Request-Id en
# la respuesta). Actua SOLO si kong.response.get_source() no es "service" (kong/pdk/response.lua l. 347): un 503 que
# manda el propio servicio (AP-BD-06...) pasa intacto. En header_filter arma el cuerpo y en body_filter lo pone
# (get_raw_body/set_raw_body). El trazaId se vuelve a validar (UUID o 32 hex, como VALIDAR_X_REQUEST_ID): el sandbox
# no trae cjson y se concatena en JSON.
ERRORES_DEL_BORDE = {
    502: ("AP-BOR-01", "No pudimos completar tu pedido por un problema de comunicación. Volvé a intentar en unos minutos."),
    503: ("AP-BOR-02", "Este servicio no está disponible en este momento. Volvé a intentar en unos minutos."),
    504: ("AP-BOR-03", "El servicio tardó demasiado en responder. Antes de repetir la operación, revisá si ya quedó registrada."),
}
ERROR_DEL_BORDE_ENCABEZADO = (
    "local e = ({"
    + ", ".join(f'[{s}] = {{"{c}", "{m}"}}' for s, (c, m) in sorted(ERRORES_DEL_BORDE.items()))
    + "})[kong.response.get_status()]\n"
    'if e == nil or kong.response.get_source() == "service" then return end\n'
    'local t = kong.response.get_header("X-Request-Id")\n'
    'if type(t) ~= "string" or not ((#t == 36 and t:match("^' + HEX * 8 + "%-" + HEX * 4 + "%-" + HEX * 4
    + "%-" + HEX * 4 + "%-" + HEX * 12 + '$")) or (#t == 32 and t:match("^' + HEX * 32 + '$"))) then t = nil end\n'
    "kong.ctx.plugin.cuerpo = '{\"codigo\":\"' .. e[1] .. '\",\"mensaje\":\"' .. e[2] .. '\"'"
    " .. (t and (',\"trazaId\":\"' .. t .. '\"') or '') .. '}'\n"
    'kong.response.clear_header("Content-Length")\n'
    'kong.response.set_header("Content-Type", "application/json; charset=utf-8")'
)
ERROR_DEL_BORDE_CUERPO = (
    "local c = kong.ctx.plugin.cuerpo\n"
    "if c == nil then return end\n"
    "if kong.response.get_raw_body() ~= nil then kong.response.set_raw_body(c) end"
)

CORS_LOCAL = ["http://localhost:4200"]


def origen_cors(origen: str) -> str:
    """El origen como regex anclada. Kong 3.9 (cors/handler.lua, configure_origin) manda
    `Access-Control-Allow-Origin: <origen>` a CUALQUIER peticion si hay un solo origen
    literal, y `*` si la lista esta vacia. Como regex, solo responde al Origin que coincide."""
    return "^" + re.escape(origen) + "$"
CORS_METODOS = ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"]
CORS_CABECERAS = ["Authorization", "Content-Type", "X-Request-Id"]

CABECERA = """# GENERADO por scripts/generar_gateway.py — no editar a mano (ADR-060).
#
# Kong Gateway OSS 3.9.1, DB-less. Un service + upstream por servicio de
# scripts/modelo.py -> PREFIJOS (el upstream, solo con mas de una replica), una route por prefijo real, una route por cada
# operacion `@Publico` del codigo (sin `jwt`), y `rate-limiting` en las rutas de
# RUTAS_SENSIBLES. La clave publica de identidad y los origenes de CORS del entorno
# desplegado los inyecta la imagen al arrancar (despliegue/kong/inyectar.lua).
"""


def anfitrion(servicio: str) -> str:
    return ANFITRION.get(servicio, servicio)


def _publicas_de(directorio: Path) -> list[tuple[str, str, str]]:
    """(operationId, METODO, camino) de cada metodo `@Publico` del servicio."""
    contratos = sorted(directorio.glob("src/main/resources/openapi/*.yaml"))
    if not contratos:
        return []
    operaciones = {}
    for contrato in contratos:
        for camino, metodos in (yaml.safe_load(contrato.read_text(encoding="utf-8")).get("paths") or {}).items():
            for metodo, op in metodos.items():
                if isinstance(op, dict) and "operationId" in op:
                    operaciones[op["operationId"]] = (metodo.upper(), camino)

    encontradas = []
    for fuente in sorted(directorio.glob("src/main/java/**/*.java")):
        texto = fuente.read_text(encoding="utf-8")
        if "@Publico" not in texto:
            continue
        # La anotacion puede llevar un motivo con parentesis y comillas, y el metodo otras
        # anotaciones antes de la firma (`@Override`, `@Permiso(...)`).
        for m in re.finditer(
            r'@Publico(?:\((?:[^()"]|"[^"]*")*\))?\s+(?:@\w+(?:\([^)]*\))?\s+)*'
            r"public\s+[\w<>.,\s?]+?\s(\w+)\s*\(",
            texto,
        ):
            nombre = m.group(1)
            if nombre in operaciones:
                encontradas.append((nombre, *operaciones[nombre]))
            elif nombre != "jwks":
                # El unico @Publico sin operationId es el JWKS de identidad, que no sale por
                # /api/v1 (lo consultan los servicios por la red interna). Cualquier otro es
                # una ruta abierta que Kong no sabria donde poner: se corta aca.
                raise SystemExit(f"@Publico {fuente.relative_to(RAIZ)}::{nombre} no tiene operationId en el contrato")
    return encontradas


def operaciones_publicas() -> dict[str, list[tuple[str, str, str]]]:
    publicas = {}
    for servicio in sorted(PREFIJOS):
        encontradas = _publicas_de(SERVICIOS / anfitrion(servicio))
        if encontradas:
            publicas[servicio] = sorted(set(encontradas))
    return publicas


def _cuerpo(camino: str) -> str:
    """El camino como regex: cada segmento `{param}` es `[^/]+` (un segmento, nunca una barra) y el resto,
    literal. Es lo que permite un prefijo con parametro (`/usuarios/{usuarioId}/documentos`, H4.S3.M4)."""
    partes = re.split(r"(\{[^}]+\})", camino)
    return "".join("[^/]+" if p.startswith("{") else re.escape(p) for p in partes)


def _regex_prefijo(prefijo: str) -> str:
    return f"~{PREFIJO_PUBLICO}(?<camino>{_cuerpo(prefijo)}(?:/.*)?)$"


def _segmentos(camino: str) -> list[str]:
    return [s for s in camino.split("/") if s]


def _cubre(general: str, especifico: str) -> bool:
    """True si `especifico` esta estrictamente debajo de `general`, segmento por segmento (un `{param}` de
    `general` acepta cualquier segmento). `/usuarios` cubre `/usuarios/{usuarioId}/documentos`; no cubre
    `/usuarios-internos` ni a si mismo."""
    g, e = _segmentos(general), _segmentos(especifico)
    return len(g) < len(e) and all(a == b or a.startswith("{") for a, b in zip(g, e))


def anidado_bajo_otro(servicio: str, prefijo: str, prefijos: dict | None = None) -> bool:
    """True si `prefijo` de `servicio` vive debajo del prefijo de OTRO servicio (H4.S3.M4)."""
    prefijos = PREFIJOS if prefijos is None else prefijos
    return any(_cubre(otro, prefijo) for svc, ps in prefijos.items() if svc != servicio for otro in ps)


def prioridad_de_prefijo(servicio: str, prefijo: str, prefijos: dict | None = None,
                         sensibles: dict | None = None) -> int:
    """La regex_priority de la route de un prefijo (o sub-prefijo sensible) de `servicio`."""
    prefijos = PREFIJOS if prefijos is None else prefijos
    sensibles = RUTAS_SENSIBLES if sensibles is None else sensibles
    if anidado_bajo_otro(servicio, prefijo, prefijos):
        return PRIORIDAD_ANIDADA
    if prefijo in sensibles.get(servicio, []) and prefijo not in prefijos[servicio]:
        return PRIORIDAD_SENSIBLE
    return PRIORIDAD_GENERAL


def _regex_exacto(camino: str) -> str:
    return f"~{PREFIJO_PUBLICO}(?<camino>{_cuerpo(camino)})$"


def caminos_del_simulador() -> list[str]:
    """Los caminos `/qr/simulador/...` del contrato de aportes (la fuente es aportes.yaml, no una lista)."""
    caminos = set()
    for contrato in sorted((SERVICIOS / anfitrion(SIMULADOR_SERVICIO)).glob("src/main/resources/openapi/*.yaml")):
        for camino in (yaml.safe_load(contrato.read_text(encoding="utf-8")).get("paths") or {}):
            if camino == SIMULADOR_PREFIJO or camino.startswith(SIMULADOR_PREFIJO + "/"):
                caminos.add(camino)
    if not caminos:
        raise SystemExit(f"aportes.yaml no declara ningun camino bajo {SIMULADOR_PREFIJO}: revisar H3.S2.M6")
    return sorted(caminos)


def comprobar_rutas_solo_test() -> None:
    """Cada ruta de rutas-solo-test.yml existe en el contrato de su servicio (H3.S2.M7): una lista que nombra un
    camino que nadie sirve es un bloqueo que no bloquea nada y esconde que la ruta real cambio de nombre."""
    for ruta in RUTAS_SOLO_TEST:
        caminos = set()
        for contrato in sorted((SERVICIOS / anfitrion(ruta["servicio"])).glob("src/main/resources/openapi/*.yaml")):
            caminos |= set(yaml.safe_load(contrato.read_text(encoding="utf-8")).get("paths") or {})
        if not any(c == ruta["camino"] or c.startswith(ruta["camino"] + "/") for c in caminos):
            raise SystemExit(f"{RUTAS_SOLO_TEST_ARCHIVO.name}: el contrato de {ruta['servicio']} no declara "
                             f"{ruta['camino']}: revisar H3.S2.M7")


def _bajo_sensible(servicio: str, camino: str) -> bool:
    return any(camino == s or camino.startswith(s + "/") for s in RUTAS_SENSIBLES.get(servicio, []))


def _limite_sensible(propio: dict | None = None) -> dict:
    return {
        "name": "rate-limiting",
        "config": {
            "second": LIMITE_SENSIBLE_POR_SEGUNDO,
            **(propio or {}),
            "policy": "redis",
            "limit_by": "ip",
            "fault_tolerant": False,
            "hide_client_headers": False,
            "redis": dict(REDIS),
        },
    }


def _topes_de_aviso() -> list[dict]:
    """Frecuencia por IP y tamano de un aviso de la pasarela (modelo.AVISOS_DE_PASARELA)."""
    return [
        {"name": "rate-limiting", "config": {**LIMITE_DE_AVISOS, "policy": "local", "limit_by": "ip", "hide_client_headers": False}},
        {"name": "request-size-limiting",
         "config": {"allowed_payload_size": TOPE_DE_AVISO_KB, "size_unit": "kilobytes", "require_content_length": False}},
    ]


def _plugins_de_publica(servicio: str, operacion: str, camino: str) -> list[dict]:
    if operacion in AVISOS_DE_PASARELA:
        return _topes_de_aviso()
    return [_limite_sensible(LIMITES_POR_IP.get(operacion))] if _bajo_sensible(servicio, camino) else []


def _limite_en_vivo() -> dict:
    return {
        "name": "rate-limiting",
        "config": {
            "minute": LIMITE_EN_VIVO_POR_MINUTO,
            "policy": "redis",
            "limit_by": "ip",
            "fault_tolerant": False,
            "hide_client_headers": False,
            "redis": dict(REDIS),
        },
    }


def _jwt() -> dict:
    return {
        "name": "jwt",
        "config": {
            "key_claim_name": "kid",
            "claims_to_verify": ["exp"],
            "header_names": ["authorization"],
            "uri_param_names": [],
            "cookie_names": [],
            "run_on_preflight": False,
        },
    }


def _slug(texto: str) -> str:
    return re.sub(r"[^a-z0-9]+", "-", texto.lower()).strip("-")


def _regex_bloqueo(prefijo: str) -> str:
    """El bloqueo de produccion no puede depender de como escriba el cliente el camino (H3.S2.M6, ronda 5).

    `(?i)` (despues de `~/`, que Kong exige al principio): `/qr/SIMULADOR` o `/API/V1/QR/Simulador` caen igual. Cada `/` interno admite tambien
    `%2F`/`%2f` (Kong no decodifica los reservados; `%73` y demas no reservados ya llegan decodificados
    al router). Despues del nombre, cualquier caracter que no siga un identificador (`/`, `%`, `;`, `.`)
    tambien corta: `simulador%2Fpagar`, `simulador;x=1`, `simulador.json`. Probado contra Kong real
    (evidencia/B7-bloqueo-produccion.txt).
    """
    segmentos = [_segmento(s) for s in prefijo.strip("/").split("/")]
    cuerpo = "(?:/|%2f)+" + "(?:/|%2f)+".join(segmentos)
    # Kong exige que un camino regex empiece con `~/`: el flag va despues de la primera barra.
    return f"~/(?i){PREFIJO_PUBLICO.lstrip('/')}(?<camino>{cuerpo}(?:[^a-z0-9_-].*)?)$"


def _regex_doble_codificacion(prefijo: str) -> str:
    """`%25` (un `%` codificado) despues del primer segmento del simulador: `/qr/%2573imulador` (doble
    codificacion de `s`) Kong no lo decodifica y llegaria a aportes por el prefijo `/qr`. Ningun camino
    legitimo de `/qr` lleva `%25` (sus parametros son UUID): se corta entero (probado contra Kong real)."""
    segmentos = prefijo.strip("/").split("/")
    primero = re.escape(segmentos[0])
    # H3.S2.M7: con mas de dos segmentos (`/cuentas-bancarias/{id}/verificacion-de-prueba`) el `%25` puede ir en
    # cualquiera de los siguientes, no solo en el segundo. Con dos (el simulador) la regex queda como estaba.
    intermedios = f"(?:[^/]*(?:/|%2f)+){{0,{len(segmentos) - 2}}}" if len(segmentos) > 2 else ""
    return f"~/(?i){PREFIJO_PUBLICO.lstrip('/')}(?<camino>(?:/|%2f)+{primero}(?:/|%2f)+{intermedios}[^/]*%25.*)$"


def _segmento(segmento: str) -> str:
    """Un segmento del camino para la regex de bloqueo: `{x}` del contrato es cualquier segmento (incluso vacio)."""
    return "[^/]*" if re.fullmatch(r"\{[^}]+\}", segmento) else re.escape(segmento)


def _termina_404() -> list[dict]:
    """Plugins de una route que corta con 404 sin reenviar.

    El `request-transformer` de la route (vacio, no toca nada) REEMPLAZA al global para esta route: el global
    reescribe el URI a `camino` y, si el path trae `%2f` justo despues de `/api/v1`, `camino` no empieza con
    `/` y Kong responde 500 «path must start with /» antes de llegar a `request-termination` (REV-B5)."""
    return [
        {"name": "request-transformer", "config": {}},
        {
            "name": "request-termination",
            "config": {"status_code": 404, "content_type": "application/json", "body": '{"message":"no Route matched with those values"}'},
        },
    ]


# La app compara este valor con el que trae compilado (`versionDeContratoCompilada`, apps/movil). Si no coinciden, le dice a la
# persona que hay una version nueva y que la actualice. Se sube, en los dos lados a la vez, cuando una app vieja deja de poder
# operar. 2: transferir y comprar exigen el codigo de confirmacion. 3: hay apps instaladas que dicen 2 y no piden ese codigo al comprar.
CONTRATO_DE_LA_APP = "3"


def _bloqueo_de_separadores() -> dict:
    alternativas = "|".join(re.escape(x) for x in SEPARADORES_CODIFICADOS)
    return {
        "name": "gateway--separadores-codificados-fuera-de-produccion",
        "paths": [f"~/(?i){PREFIJO_PUBLICO.lstrip('/')}(?<camino>.*(?:{alternativas}).*)$"],
        "regex_priority": PRIORIDAD_SEPARADORES,
        "plugins": _termina_404(),
    }


def _bloqueos_solo_test() -> list[dict]:
    """Una route de corte por ruta de la lista. Dos rutas del mismo servicio y largo (`/erp/x/{id}/y`) dan la MISMA regex
    de doble codificacion: queda solo en la primera, asi cada camino tiene una unica route ganadora."""
    vistos: set[str] = set()
    bloqueos = [_bloqueo_solo_test(r) for r in RUTAS_SOLO_TEST]
    for b in bloqueos:
        b["paths"] = [p for p in b["paths"] if not (p in vistos or vistos.add(p))]
    return bloqueos


def _bloqueo_solo_test(ruta: dict) -> dict:
    """Produccion: una ruta solo-TEST (`/api/v1/qr/simulador/**`, `/api/v1/cuentas-bancarias/{id}/verificacion-de-
    prueba/**`, y sus variantes de mayusculas y codificacion) no llega a ningun servicio (H3.S2.M6, H3.S2.M7). Es la
    UNICA aparicion de su camino en kong.desplegado.yml: una route sin service que solo responde 404 (cumplimiento
    por intencion, ADR-060)."""
    return {
        "name": f"gateway--{ruta['nombre']}-fuera-de-produccion",
        "paths": [_regex_bloqueo(ruta["camino"]), _regex_doble_codificacion(ruta["camino"])],
        "regex_priority": PRIORIDAD_BLOQUEO,
        "plugins": _termina_404(),
    }


# Armar un PDF puede llevar hasta 60 s en el servicio (PdfDeDocumento.TIEMPO_MAXIMO): con los 15 s de siempre el borde
# cortaba antes y la persona veia un error de algo que el servidor iba a entregar. Kong lo declara por service, pero deja
# cambiarlo en la peticion: la route lleva su pre-function, que reemplaza a la global y por eso repite lo que aquella hace.
RUTAS_LARGAS = {"nucleo_financiero": ["/extractos"]}
TIMEOUT_LARGO_MS = 75000
# En produccion inyectar.lua admite este codigo por huella (HUELLA_ESPERA_LARGA): si cambia, cambia alla tambien.
ESPERA_LARGA = f"kong.service.set_timeouts(3000, {TIMEOUT_LARGO_MS}, {TIMEOUT_LARGO_MS})"


def configuracion(entorno: str) -> dict:
    if entorno not in dict(SALIDAS):
        raise ValueError(f"entorno desconocido: {entorno}")
    comprobar_rutas_solo_test()
    publicas = operaciones_publicas()
    services, upstreams = [], []

    for servicio in sorted(PREFIJOS):
        host = anfitrion(servicio)
        replicas = REPLICAS_GATEWAY.get(servicio, 1) if entorno == "local" else 1
        # Con UNA replica no hay balanceador: Kong va directo al contenedor. Sacarla no ayuda a nadie, no hay otra; y al
        # volver de un reinicio el balanceador tarda hasta un minuto en verla (REQUERY_INTERVAL = 30, fijo en Kong),
        # mientras que el nombre directo se vuelve a resolver en KONG_DNS_VALID_TTL. despliegue/kong/probar_caida.sh.
        balanceado = replicas > 1
        if balanceado:
            upstreams.append({
                "name": f"{host}.upstream",
                "algorithm": ALGORITMO,
                "healthchecks": SALUD,
                "targets": [
                    {"target": f"{host if i == 1 else f'{host}-{i}'}:{PUERTO}", "weight": 100}
                    for i in range(1, replicas + 1)
                ],
            })

        routes = []
        sensibles = RUTAS_SENSIBLES.get(servicio, [])
        # Un sub-prefijo sensible (`/billetera/retiros`) es su propia route; un prefijo
        # entero sensible (`/sesiones`) es la misma route del prefijo, con el limite.
        for prefijo in sorted(set(PREFIJOS[servicio]) | set(sensibles)):
            sensible = prefijo in sensibles
            plugins = [_jwt()] + ([_limite_sensible()] if sensible else [])
            if prefijo in RUTAS_LARGAS.get(servicio, []):
                plugins.append({"name": "pre-function", "config": {"access": [
                    VALIDAR_X_REQUEST_ID,
                    ESPERA_LARGA,
                ]}})
            routes.append({
                "name": f"{host}--{_slug(prefijo)}",
                "paths": [_regex_prefijo(prefijo)],
                "strip_path": False,
                "preserve_host": False,
                "regex_priority": prioridad_de_prefijo(servicio, prefijo),
                "plugins": plugins,
            })
        for operacion, metodo, camino in publicas.get(servicio, []):
            routes.append({
                "name": f"{host}--publico--{_slug(operacion)}",
                "methods": [metodo],
                "paths": [_regex_exacto(camino)],
                "strip_path": False,
                "preserve_host": False,
                "regex_priority": PRIORIDAD_PUBLICA,
                "plugins": _plugins_de_publica(servicio, operacion, camino),
            })
        for camino in RUTAS_EN_VIVO.get(servicio, []):
            routes.append({
                "name": f"{host}--en-vivo--{_slug(camino)}",
                "methods": ["GET"],
                "paths": [_regex_exacto(camino)],
                "strip_path": False,
                "preserve_host": False,
                "regex_priority": PRIORIDAD_PUBLICA,
                "plugins": [_limite_en_vivo()],
            })
        if servicio == SIMULADOR_SERVICIO and entorno in ENTORNOS_CON_SIMULADOR:
            for camino in caminos_del_simulador():
                routes.append({
                    "name": f"{host}--simulador--{_slug(camino)}",
                    "paths": [_regex_exacto(camino)],
                    "strip_path": False,
                    "preserve_host": False,
                    "regex_priority": PRIORIDAD_SIMULADOR,
                    "plugins": [_jwt()] + ([_limite_sensible()] if _bajo_sensible(servicio, camino) else []),
                })

        services.append({
            "name": host,
            "protocol": "http",
            "host": f"{host}.upstream" if balanceado else host,
            "port": PUERTO,
            "connect_timeout": 3000,
            "read_timeout": TIMEOUT_EN_VIVO_MS if servicio in RUTAS_EN_VIVO else 15000,
            "write_timeout": TIMEOUT_EN_VIVO_MS if servicio in RUTAS_EN_VIVO else 15000,
            # Sin otra replica, reintentar es esperar tres veces a la misma: un servicio colgado cortaba a los 45 s, no a los 15.
            "retries": 2 if balanceado else 0,
            "routes": routes,
        })

    for s in services:
        for r in s["routes"]:
            if not r["plugins"]:
                del r["plugins"]

    return {
        "_format_version": "3.0",
        "_transform": True,
        "services": services,
        "upstreams": upstreams,
        "routes": [*([] if entorno in ENTORNOS_CON_SIMULADOR
                      else [_bloqueo_de_separadores(), *_bloqueos_solo_test()]), {
            # ADR-060 §10: la sonda de conectividad de las apps. No toca ningun servicio.
            "name": "gateway--version",
            # Con `camino` como toda route: el request-transformer global corre antes que
            # request-termination y sin captura reescribe el URI a "" (500, probado).
            "paths": [f"~{PREFIJO_PUBLICO}(?<camino>/version)$"],
            "methods": ["GET"],
            "regex_priority": PRIORIDAD_PUBLICA,
            "plugins": [{
                "name": "request-termination",
                "config": {
                    "status_code": 200,
                    "content_type": "application/json",
                    "body": f'{{"servicio":"gateway","estado":"en linea","contrato":"{CONTRATO_DE_LA_APP}"}}',
                },
            }],
        }],
        "consumers": [{"username": "aportaya-identidad"}],
        "plugins": [
            {"name": "request-transformer", "config": {"replace": {"uri": "$(uri_captures.camino)"}}},
            {"name": "pre-function", "config": {"access": [VALIDAR_X_REQUEST_ID]}},
            {"name": "correlation-id", "config": {"header_name": "X-Request-Id", "generator": "uuid", "echo_downstream": True}},
            {"name": "post-function", "config": {"header_filter": [ERROR_DEL_BORDE_ENCABEZADO],
                                                 "body_filter": [ERROR_DEL_BORDE_CUERPO]}},
            {
                "name": "cors",
                "config": {
                    # Desplegado: los pone inyectar.lua desde APORTAYA_CORS_ORIGENES; vacio no arranca.
                    "origins": [origen_cors(o) for o in CORS_LOCAL] if entorno == "local" else [],
                    "methods": CORS_METODOS,
                    "headers": CORS_CABECERAS,
                    "exposed_headers": ["X-Request-Id"],
                    "credentials": False,
                    "max_age": 600,
                },
            },
            {
                "name": "rate-limiting",
                "config": {"second": LIMITE_GLOBAL_POR_SEGUNDO, "policy": "local", "limit_by": "ip"},
            },
            {
                "name": "response-transformer",
                "config": {"add": {"headers": [
                    "X-Content-Type-Options:nosniff",
                    "X-Frame-Options:DENY",
                    "Referrer-Policy:no-referrer",
                    "Cache-Control:no-store",
                ]}},
            },
            {
                "name": "opentelemetry",
                "config": {
                    "traces_endpoint": "http://otel-collector:4318/v1/traces",
                    # PED-D3 (lote D): Tempo busca el borde por `service.name="kong"`.
                    "resource_attributes": {"service.name": "kong"},
                    # `header_type` esta deprecado en 3.9 (schema.lua): se usa `propagation`.
                    "propagation": {"extract": ["w3c"], "inject": ["preserve"], "default_format": "w3c"},
                },
            },
        ],
    }


# --- Humo de Kong (H3.S4.M2) -------------------------------------------------------------
# Sale de la MISMA configuracion: una peticion por servicio sin token (401 de Kong), una por
# operacion @Publico (Kong no la corta), y lo transversal (version, CORS, cabeceras, 404 fuera
# de /api/v1, correlacion). Las de `con sesion` necesitan {{token}}; sin token se saltean y
# lo dicen. El limite por tasa no va aca: depende del reloj y ya tiene su prueba (H3.S2.M2).
UUID_DE_PRUEBA = "00000000-0000-4000-8000-000000000000"
ID_CLIENTE = "0b1c2d3e-0000-4000-8000-00000000beef"
ID_CLIENTE_HEX = "0b1c2d3e00004000800000000000beef"
ID_CLIENTE_INVALIDO = "<script>alert(1)</script>"


def _peticion(nombre, metodo, camino, pruebas, cabeceras=(), cuerpo=None):
    item = {
        "name": nombre,
        "event": [{"listen": "test", "script": {"type": "text/javascript", "exec": pruebas}}],
        "request": {
            "method": metodo,
            "header": [{"key": k, "value": v} for k, v in cabeceras],
            "url": {"raw": "{{base_url}}" + camino, "host": ["{{base_url}}"], "path": [s for s in camino.split("/") if s]},
        },
    }
    if cuerpo is not None:
        item["request"]["body"] = {"mode": "raw", "raw": cuerpo, "options": {"raw": {"language": "json"}}}
    return item


def _camino_de_ejemplo(camino: str) -> str:
    return re.sub(r"\{[^}]+\}", UUID_DE_PRUEBA, camino)


def coleccion_de_humo() -> dict:
    config = configuracion("local")
    publicas = operaciones_publicas()
    sin_token, abiertas = [], []
    for servicio in sorted(PREFIJOS):
        host = anfitrion(servicio)
        # La sonda usa un prefijo de negocio: la ruta comun de envios fallidos no identifica al servicio.
        prefijo = sorted(p for p in PREFIJOS[servicio] if not p.startswith("/envios-fallidos/"))[0]
        sin_token.append(_peticion(
            f"{host} · {prefijo} sin token -> 401 de Kong", "GET", f"{PREFIJO_PUBLICO}{prefijo}",
            ["pm.test('401', () => pm.response.to.have.status(401));",
             "pm.test('lo corta Kong (plugin jwt), no el servicio', () => pm.expect(pm.response.json().message).to.eql('Unauthorized'));",
             "pm.test('trae X-Request-Id', () => pm.expect(pm.response.headers.get('X-Request-Id')).to.match(/^[0-9a-f-]{36}$/));"]))
        for operacion, metodo, camino in publicas.get(servicio, []):
            abiertas.append(_peticion(
                f"{host} · @Publico {operacion} ({metodo} {camino})", metodo, f"{PREFIJO_PUBLICO}{_camino_de_ejemplo(camino)}",
                ["pm.test('Kong no exige token en una ruta @Publico', () => pm.expect(pm.response.code).to.not.eql(401));",
                 "pm.test('Kong la enruta (hay route)', () => pm.expect(pm.response.text()).to.not.include('no Route matched'));"],
                cabeceras=[("Content-Type", "application/json")], cuerpo="{}" if metodo in ("POST", "PUT", "PATCH") else None))
    con_sesion = [
        _peticion("identidad · GET /permisos con token -> 200", "GET", f"{PREFIJO_PUBLICO}/permisos",
                  ["if (!pm.variables.get('token')) { pm.test.skip('sin {{token}}', () => {}); return; }",
                   "pm.test('200', () => pm.response.to.have.status(200));",
                   "pm.test('el servicio recibio /permisos (sin /api/v1)', () => pm.expect(pm.response.json()).to.be.an('array'));"],
                  cabeceras=[("Authorization", "Bearer {{token}}")]),
        _peticion("aportes · GET /pagos/proveedores con token -> 200 (upstream balanceado)", "GET", f"{PREFIJO_PUBLICO}/pagos/proveedores",
                  ["if (!pm.variables.get('token')) { pm.test.skip('sin {{token}}', () => {}); return; }",
                   "pm.test('200', () => pm.response.to.have.status(200));"],
                  cabeceras=[("Authorization", "Bearer {{token}}")]),
    ]
    transversal = [
        _peticion("version -> 200 sin token, con las cabeceras del borde", "GET", f"{PREFIJO_PUBLICO}/version",
                  ["pm.test('200', () => pm.response.to.have.status(200));",
                   "pm.test('cuerpo', () => pm.expect(pm.response.json().estado).to.eql('en linea'));",
                   "pm.test('nosniff', () => pm.expect(pm.response.headers.get('X-Content-Type-Options')).to.eql('nosniff'));",
                   "pm.test('DENY', () => pm.expect(pm.response.headers.get('X-Frame-Options')).to.eql('DENY'));",
                   "pm.test('no-store', () => pm.expect(pm.response.headers.get('Cache-Control')).to.eql('no-store'));",
                   "pm.test('sin Server ni Via', () => { pm.expect(pm.response.headers.has('Server')).to.be.false; pm.expect(pm.response.headers.has('Via')).to.be.false; });"]),
        _peticion("X-Request-Id del cliente se devuelve igual", "GET", f"{PREFIJO_PUBLICO}/version",
                  [f"pm.test('eco', () => pm.expect(pm.response.headers.get('X-Request-Id')).to.eql('{ID_CLIENTE}'));"],
                  cabeceras=[("X-Request-Id", ID_CLIENTE)]),
        _peticion("X-Request-Id de 32 hex del cliente se devuelve igual", "GET", f"{PREFIJO_PUBLICO}/version",
                  [f"pm.test('eco', () => pm.expect(pm.response.headers.get('X-Request-Id')).to.eql('{ID_CLIENTE_HEX}'));"],
                  cabeceras=[("X-Request-Id", ID_CLIENTE_HEX)]),
        _peticion("X-Request-Id arbitrario del cliente se reemplaza por un UUID de Kong", "GET", f"{PREFIJO_PUBLICO}/version",
                  ["pm.test('no se refleja', () => pm.expect(pm.response.headers.get('X-Request-Id')).to.not.include('script'));",
                   "pm.test('UUID propio', () => pm.expect(pm.response.headers.get('X-Request-Id')).to.match(/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/));"],
                  cabeceras=[("X-Request-Id", ID_CLIENTE_INVALIDO)]),
        *[_peticion(f"{anfitrion(svc)} · canal en vivo {camino} sin token -> llega al servicio (no 401 de Kong)", "GET",
                    f"{PREFIJO_PUBLICO}{camino}",
                    ["pm.test('Kong no exige jwt en el handshake del socket', () => pm.expect(pm.response.code).to.not.eql(401));",
                     "pm.test('Kong la enruta (hay route)', () => pm.expect(pm.response.text()).to.not.include('no Route matched'));",
                     "pm.test('limite por IP propio', () => pm.expect(pm.response.headers.get('RateLimit-Limit')).to.exist);"])
          for svc, caminos in sorted(RUTAS_EN_VIVO.items()) for camino in caminos],
        _peticion("fuera de /api/v1 (actuator) -> 404", "GET", "/actuator/health",
                  ["pm.test('404', () => pm.response.to.have.status(404));"]),
        _peticion("ruta inexistente bajo un prefijo parecido -> 404", "GET", f"{PREFIJO_PUBLICO}/aportesX",
                  ["pm.test('404', () => pm.response.to.have.status(404));"]),
        _peticion("CORS preflight del origen permitido -> ACAO", "OPTIONS", f"{PREFIJO_PUBLICO}/grupos",
                  ["pm.test('200', () => pm.response.to.have.status(200));",
                   "pm.test('ACAO = origen', () => pm.expect(pm.response.headers.get('Access-Control-Allow-Origin')).to.eql(pm.variables.get('origen_permitido')));"],
                  cabeceras=[("Origin", "{{origen_permitido}}"), ("Access-Control-Request-Method", "POST")]),
        _peticion("CORS preflight de un origen ajeno -> sin ACAO", "OPTIONS", f"{PREFIJO_PUBLICO}/grupos",
                  ["pm.test('sin ACAO', () => pm.expect(pm.response.headers.has('Access-Control-Allow-Origin')).to.be.false);"],
                  cabeceras=[("Origin", "https://sitio-ajeno.example"), ("Access-Control-Request-Method", "POST")]),
    ]
    return {
        "info": {
            "name": "Kong · humo de la entrada publica (GENERADO por scripts/generar_gateway.py)",
            "description": "ADR-060 / H3.S4.M2. No editar a mano. Variables: base_url, origen_permitido, token (opcional).",
            "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
        },
        "variable": [
            {"key": "base_url", "value": "http://localhost"},
            {"key": "origen_permitido", "value": CORS_LOCAL[0]},
            {"key": "token", "value": ""},
        ],
        "item": [
            {"name": "1 · transversal", "item": transversal},
            {"name": "2 · sin token -> 401 (una por servicio)", "item": sin_token},
            {"name": "3 · rutas @Publico: Kong no las corta", "item": abiertas},
            {"name": "4 · con sesion ({{token}})", "item": con_sesion},
        ],
    }


def emitir_humo() -> str:
    import json
    return json.dumps(coleccion_de_humo(), ensure_ascii=False, indent=2) + "\n"


def emitir(entorno: str) -> str:
    return CABECERA + yaml.safe_dump(configuracion(entorno), sort_keys=False, allow_unicode=True, width=200)


def main() -> None:
    argumentos = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    argumentos.add_argument("--verificar", action="store_true", help="falla si lo versionado no coincide con lo generado")
    opciones = argumentos.parse_args()

    desactualizados = []
    for entorno, salida in SALIDAS:
        texto = emitir(entorno)
        if opciones.verificar:
            if not salida.exists() or salida.read_text(encoding="utf-8") != texto:
                desactualizados.append(str(salida.relative_to(RAIZ)))
            continue
        salida.parent.mkdir(parents=True, exist_ok=True)
        salida.write_text(texto, encoding="utf-8")
        config = configuracion(entorno)
        rutas = sum(len(s["routes"]) for s in config["services"]) + len(config["routes"])
        print(f"{salida.relative_to(RAIZ)} — {len(config['services'])} servicios, {rutas} routes, "
              f"{sum(len(u['targets']) for u in config['upstreams'])} targets")
    humo = emitir_humo()
    if opciones.verificar:
        if not SALIDA_HUMO.exists() or SALIDA_HUMO.read_text(encoding="utf-8") != humo:
            desactualizados.append(str(SALIDA_HUMO.relative_to(RAIZ)))
    else:
        SALIDA_HUMO.parent.mkdir(parents=True, exist_ok=True)
        SALIDA_HUMO.write_text(humo, encoding="utf-8")
        print(f"{SALIDA_HUMO.relative_to(RAIZ)} — humo de Kong")
    if desactualizados:
        sys.exit("desactualizado (correr python3 scripts/generar_gateway.py): " + ", ".join(desactualizados))


if __name__ == "__main__":
    main()
