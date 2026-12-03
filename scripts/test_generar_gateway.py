#!/usr/bin/env python3
"""
Pruebas del generador de la configuracion de Kong (ADR-059).

    python3 -I scripts/test_generar_gateway.py      (desde la raiz del repo)

Sin dobles: corren contra el modelo, los contratos OpenAPI y el codigo real de servicios/,
que es lo que la entrada publica tiene que reflejar. La validacion de Kong
(`kong config parse`) y el comportamiento (401/429/balanceo) se ejercitan aparte, contra
Kong de verdad (evidencia H3.S2.* y H3.S3.*).
"""

import pathlib
import re
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import generar_gateway as gg  # noqa: E402
from modelo import PREFIJOS, REPLICAS_GATEWAY, RUTAS_SENSIBLES  # noqa: E402


def _rutas(config):
    return {r["name"]: (s["name"], r) for s in config["services"] for r in s["routes"]}


def _plugins(route):
    return {p["name"]: p["config"] for p in route.get("plugins", [])}


def _camino(route, url):
    """Lo que el regex de la route le deja al servicio, o None si no matchea."""
    for patron in route["paths"]:
        m = re.match(patron[1:].replace("(?<camino>", "(?P<camino>"), url)
        if m:
            return m.group("camino")
    return None


class GenerarGatewayTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.local = gg.configuracion("local")
        cls.desplegado = gg.configuracion("desplegado")
        cls.rutas = _rutas(cls.local)

    def test_una_route_por_prefijo_real_y_nada_mas(self):
        generales = {(s, r["paths"][0]) for s, r in self.rutas.values() if "--publico--" not in r["name"]}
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
        for u in self.desplegado["upstreams"]:
            self.assertEqual(len(u["targets"]), 1, u["name"])

    def test_upstreams_con_salud_activa_y_pasiva(self):
        for u in self.local["upstreams"]:
            # round-robin: least-connections de Kong 3.9.1 da 500 en el failover (ADR-059 §9).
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
        self.assertFalse(cors(self.local)["credentials"])

    def test_opentelemetry_al_collector_como_kong_con_w3c(self):
        # PED-D3: el Collector del lote D (despliegue/observabilidad) recibe OTLP/HTTP en otel-collector:4318.
        for config in (self.local, self.desplegado):
            otel = next(p for p in config["plugins"] if p["name"] == "opentelemetry")["config"]
            self.assertEqual(otel["traces_endpoint"], "http://otel-collector:4318/v1/traces")
            self.assertEqual(otel["resource_attributes"], {"service.name": "kong"})
            self.assertEqual(otel["propagation"]["extract"], ["w3c"])
            self.assertEqual(otel["propagation"]["default_format"], "w3c")

    def test_la_clave_publica_no_se_versiona(self):
        for config in (self.local, self.desplegado):
            for consumidor in config["consumers"]:
                self.assertNotIn("jwt_secrets", consumidor)

    def test_lo_versionado_esta_al_dia(self):
        for salida, entorno in ((gg.SALIDA_LOCAL, "local"), (gg.SALIDA_DESPLEGADO, "desplegado")):
            self.assertEqual(salida.read_text(encoding="utf-8"), gg.emitir(entorno), salida.name)

    def test_toda_route_captura_camino(self):
        # Sin `camino`, el request-transformer global deja el URI vacio y Kong responde 500.
        todas = [r for s in self.local["services"] for r in s["routes"]] + self.local["routes"]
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

    def test_es_deterministico(self):
        self.assertEqual(gg.emitir("local"), gg.emitir("local"))


if __name__ == "__main__":
    unittest.main(verbosity=2)
