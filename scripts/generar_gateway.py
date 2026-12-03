#!/usr/bin/env python3
"""Genera la configuracion declarativa de Kong (DB-less) desde el modelo y el codigo.

ADR-059: la entrada publica es Kong Gateway OSS 3.9.1 en modo DB-less. Su configuracion
se GENERA, no se escribe a mano, por la misma razon que el compose (ADR-025): un prefijo
nuevo en el modelo tiene que aparecer solo en la entrada publica, y cuarenta bloques
copiados a mano divergen en cuanto alguien toca uno.

    python3 scripts/generar_gateway.py            # escribe las dos salidas
    python3 scripts/generar_gateway.py --verificar  # falla si lo versionado esta desactualizado

Lee
    scripts/modelo.py -> PREFIJOS, RUTAS_SENSIBLES, REPLICAS_GATEWAY
    servicios/*/src/main/java/**/*.java       los metodos anotados `@Publico`
    servicios/*/src/main/resources/openapi/*.yaml  el operationId de cada uno (metodo + camino)
Escribe
    despliegue/kong/kong.yml              maquina de desarrollo (replicas de REPLICAS_GATEWAY)
    despliegue/kong/kong.desplegado.yml   TEST/produccion (una replica por servicio)

Lo que NO esta en estos archivos, a proposito (ADR-059 §5 y §8): la clave publica de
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

from modelo import PREFIJOS, REPLICAS_GATEWAY, RUTAS_SENSIBLES

RAIZ = Path(__file__).resolve().parent.parent
SERVICIOS = RAIZ / "servicios"
SALIDA_LOCAL = RAIZ / "despliegue/kong/kong.yml"
SALIDA_DESPLEGADO = RAIZ / "despliegue/kong/kong.desplegado.yml"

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

# ADR-050 + CA de H3.S2.M2: el request 11 en el mismo segundo recibe 429. Ventana fija
# de 1 s. Redis compartido: cuenta igual en todas las replicas de Kong.
LIMITE_SENSIBLE_POR_SEGUNDO = 10
# El `limit_req 100r/s` que hacia NGINX, por IP y por nodo.
LIMITE_GLOBAL_POR_SEGUNDO = 100
# `aportaya-redis` es el container_name en local (base.yml) y en TEST (/opt/aportaya).
REDIS = {"host": "aportaya-redis", "port": 6379, "timeout": 1000}

# ADR-059 §9: balanceo y salud.
ALGORITMO = "least-connections"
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
    # Pasivo: UN fallo de TCP (connect rechazado o vencido) saca a la replica. Con 3, tras un
    # `docker stop` real el reintento de least-connections volvia a elegir la replica caida
    # (tiene 0 conexiones activas) y un cliente vio un 500 (evidencia H3.S3.M3). El activo la
    # devuelve cuando /actuator/health/readiness vuelve a dar 200.
    "passive": {
        "type": "http",
        "healthy": {"successes": 5},
        "unhealthy": {
            "http_failures": 3,
            "tcp_failures": 1,
            "timeouts": 3,
            "http_statuses": [500, 502, 503, 504],
        },
    },
}

CORS_LOCAL = ["http://localhost:4200"]


def origen_cors(origen: str) -> str:
    """El origen como regex anclada. Kong 3.9 (cors/handler.lua, configure_origin) manda
    `Access-Control-Allow-Origin: <origen>` a CUALQUIER peticion si hay un solo origen
    literal, y `*` si la lista esta vacia. Como regex, solo responde al Origin que coincide."""
    return "^" + re.escape(origen) + "$"
CORS_METODOS = ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"]
CORS_CABECERAS = ["Authorization", "Content-Type", "X-Request-Id"]

CABECERA = """# GENERADO por scripts/generar_gateway.py — no editar a mano (ADR-059).
#
# Kong Gateway OSS 3.9.1, DB-less. Un service + upstream por servicio de
# scripts/modelo.py -> PREFIJOS, una route por prefijo real, una route por cada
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


def _regex_prefijo(prefijo: str) -> str:
    return f"~{PREFIJO_PUBLICO}(?<camino>{re.escape(prefijo)}(?:/.*)?)$"


def _regex_exacto(camino: str) -> str:
    partes = re.split(r"(\{[^}]+\})", camino)
    cuerpo = "".join("[^/]+" if p.startswith("{") else re.escape(p) for p in partes)
    return f"~{PREFIJO_PUBLICO}(?<camino>{cuerpo})$"


def _bajo_sensible(servicio: str, camino: str) -> bool:
    return any(camino == s or camino.startswith(s + "/") for s in RUTAS_SENSIBLES.get(servicio, []))


def _limite_sensible() -> dict:
    return {
        "name": "rate-limiting",
        "config": {
            "second": LIMITE_SENSIBLE_POR_SEGUNDO,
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


def configuracion(entorno: str) -> dict:
    publicas = operaciones_publicas()
    services, upstreams = [], []

    for servicio in sorted(PREFIJOS):
        host = anfitrion(servicio)
        replicas = REPLICAS_GATEWAY.get(servicio, 1) if entorno == "local" else 1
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
            routes.append({
                "name": f"{host}--{_slug(prefijo)}",
                "paths": [_regex_prefijo(prefijo)],
                "strip_path": False,
                "preserve_host": False,
                "regex_priority": PRIORIDAD_SENSIBLE if sensible and prefijo not in PREFIJOS[servicio] else PRIORIDAD_GENERAL,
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
                "plugins": [_limite_sensible()] if _bajo_sensible(servicio, camino) else [],
            })

        services.append({
            "name": host,
            "protocol": "http",
            "host": f"{host}.upstream",
            "port": PUERTO,
            "connect_timeout": 3000,
            "read_timeout": 15000,
            "write_timeout": 15000,
            "retries": 2,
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
        "routes": [{
            # ADR-059 §10: la sonda de conectividad de las apps. No toca ningun servicio.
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
                    "body": '{"servicio":"gateway","estado":"en linea"}',
                },
            }],
        }],
        "consumers": [{"username": "aportaya-identidad"}],
        "plugins": [
            {"name": "request-transformer", "config": {"replace": {"uri": "$(uri_captures.camino)"}}},
            {"name": "correlation-id", "config": {"header_name": "X-Request-Id", "generator": "uuid", "echo_downstream": True}},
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
                    "resource_attributes": {"service.name": "gateway"},
                    # `header_type` esta deprecado en 3.9 (schema.lua): se usa `propagation`.
                    "propagation": {"extract": ["w3c"], "inject": ["preserve"], "default_format": "w3c"},
                },
            },
        ],
    }


def emitir(entorno: str) -> str:
    return CABECERA + yaml.safe_dump(configuracion(entorno), sort_keys=False, allow_unicode=True, width=200)


def main() -> None:
    argumentos = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    argumentos.add_argument("--verificar", action="store_true", help="falla si lo versionado no coincide con lo generado")
    opciones = argumentos.parse_args()

    desactualizados = []
    for salida, entorno in ((SALIDA_LOCAL, "local"), (SALIDA_DESPLEGADO, "desplegado")):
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
    if desactualizados:
        sys.exit("desactualizado (correr python3 scripts/generar_gateway.py): " + ", ".join(desactualizados))


if __name__ == "__main__":
    main()
