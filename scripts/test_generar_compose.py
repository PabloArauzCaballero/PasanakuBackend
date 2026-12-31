#!/usr/bin/env python3
"""Test de scripts/generar_compose.py: los valores de entorno llegan como TEXTO (H3.S2.M9, P-F6-1).

    python3 -I scripts/test_generar_compose.py

Sin comillas, YAML tipa el valor antes de que Compose lo vea: `IDENTIDAD_STEP_UP_V1_HASTA: 2026-12-15T00:00:00Z`
llegaba a identidad como `2026-12-15 00:00:00 +0000 UTC` y el servicio no arrancaba (EvidenciaDeStepUpJwt.java:85).
"""

import datetime
import pathlib
import re
import subprocess
import sys
import unittest

import yaml

RAIZ = pathlib.Path(__file__).resolve().parent.parent
sys.path.insert(0, str(RAIZ / "scripts"))

import generar_compose as gc  # noqa: E402
sys.path.insert(0, str(RAIZ / "despliegue" / "host"))
import verificar_infra as vi  # noqa: E402

# Lo que YAML 1.1 (PyYAML) o 1.2 (Compose) tiparian si el valor saliera sin comillas.
TIPADOS = [
    "2026-12-15T00:00:00Z", "2026-12-15", "2026-12-15 00:00:00",  # fechas
    "true", "false", "True", "FALSE", "yes", "no", "on", "off", "y", "n",  # booleanos (1.1 y 1.2)
    "0123", "007", "0x1F", "0o17", "1e3", "99.5", "13", "-1", ".inf", ".NaN",  # numeros
    "null", "Null", "NULL", "~",  # nulo
]
TEXTOS_RAROS = ['con "comillas"', "con \\ barra", "con # numeral", "clave: valor", "- guion", "{llaves}",
                "[corchetes]", "*ancla", "&ref", "!etiqueta", "%porcentaje", "@arroba", "`tilde`", "ñandú áéí",
                " espacio al borde ", "${PERFIL_SPRING}", "${TRAZAS_HABILITADAS:-false}", "a:b,c=d"]


def como_yaml(valor):
    return yaml.safe_load(f"      CLAVE: {gc.valor_de_entorno(valor)}\n")["CLAVE"]


class ValorDeEntornoTest(unittest.TestCase):
    def test_correcto_los_valores_tipables_llegan_como_texto_identico(self):
        for valor in TIPADOS:
            with self.subTest(valor=valor):
                self.assertEqual(como_yaml(valor), valor)
                self.assertIsInstance(como_yaml(valor), str)

    def test_limite_textos_con_caracteres_de_yaml_y_no_ascii(self):
        for valor in TEXTOS_RAROS:
            with self.subTest(valor=valor):
                self.assertEqual(como_yaml(valor), valor)

    def test_limite_el_vacio_sigue_siendo_nulo_para_compose(self):
        # `CLAVE:` sin valor = «del entorno del host o sin definir»; `""` pisaria el default del application.yml.
        self.assertEqual(gc.valor_de_entorno(""), "")
        self.assertIsNone(como_yaml(""))

    def test_invalido_sin_comillas_yaml_los_tipa(self):
        # El defecto que corrige: esto es lo que pasaba antes. Si deja de tiparlos, el test de arriba no prueba nada.
        crudo = {v: yaml.safe_load(f"CLAVE: {v}\n")["CLAVE"] for v in ("2026-12-15T00:00:00Z", "true", "0123", "null", "~")}
        self.assertIsInstance(crudo["2026-12-15T00:00:00Z"], datetime.datetime)
        self.assertIs(crudo["true"], True)
        self.assertEqual(crudo["0123"], 83)  # octal en YAML 1.1
        self.assertIsNone(crudo["null"])
        self.assertIsNone(crudo["~"])


class ComposeGeneradoTest(unittest.TestCase):
    """Los compose que escribe el generador: todo valor de entorno de un servicio es texto (o nulo si es vacio)."""

    @classmethod
    def setUpClass(cls):
        for argumentos in ([], ["--coolify"]):
            subprocess.run([sys.executable, str(RAIZ / "scripts/generar_compose.py"), *argumentos],
                           check=True, capture_output=True)
        cls.compose = {
            "local": yaml.safe_load(gc.SALIDA.read_text(encoding="utf-8")),
            "coolify": yaml.safe_load(gc.SALIDA_DESPLEGADO.read_text(encoding="utf-8")),
        }

    def _entornos(self, nombre):
        servicios = self.compose[nombre]["services"]
        self.assertTrue(servicios, nombre)
        for servicio, definicion in servicios.items():
            for variable, valor in (definicion.get("environment") or {}).items():
                yield servicio, variable, valor

    def test_todo_valor_de_entorno_es_texto_o_nulo(self):
        for nombre in self.compose:
            for servicio, variable, valor in self._entornos(nombre):
                with self.subTest(compose=nombre, servicio=servicio, variable=variable):
                    self.assertTrue(valor is None or isinstance(valor, str), repr(valor))

    def test_step_up_v1_hasta_llega_como_fecha_iso_en_texto(self):
        local = dict(((s, v), x) for s, v, x in self._entornos("local"))
        self.assertEqual(local[("identidad", "IDENTIDAD_STEP_UP_V1_HASTA")], "2026-12-15T00:00:00Z")
        coolify = dict(((s, v), x) for s, v, x in self._entornos("coolify"))
        self.assertEqual(coolify[("identidad", "IDENTIDAD_STEP_UP_V1_HASTA")], "${IDENTIDAD_STEP_UP_V1_HASTA}")

    def test_los_vacios_siguen_sin_valor(self):
        local = dict(((s, v), x) for s, v, x in self._entornos("local"))
        self.assertIsNone(local[("identidad", "JWT_CLAVE_FIRMA")])

    def test_retiros_del_socio_apagados_por_omision_en_coolify(self):
        # H3 de R0 #620: TEST y produccion comparten docker-compose.coolify.yml; con `:-true` la variable pisaba el
        # false del application.yml y los retiros del socio quedaban encendidos en produccion (D4, ADR-065 §2).
        import re
        vistos = 0
        for servicio, variable, valor in self._entornos("coolify"):
            if variable in ("SOCIOS_RETIROS_HABILITADOS", "SOCIOS_RETIROS_DICTAMEN_L11"):
                vistos += 1
                with self.subTest(servicio=servicio, variable=variable):
                    m = re.fullmatch(r"\$\{" + variable + r":-([^}]*)\}", valor or "")
                    self.assertIsNotNone(m, f"{variable} sin valor por omision explicito: {valor!r}")
                    self.assertEqual(m.group(1), "false")
        self.assertGreater(vistos, 0, "nucleo-financiero debe recibir SOCIOS_RETIROS_HABILITADOS")
        local = dict(((s, v), x) for s, v, x in self._entornos("local"))
        self.assertEqual(local[("nucleo-financiero", "SOCIOS_RETIROS_HABILITADOS")], "false")

    def test_el_contacto_en_grupo_nace_apagado(self):
        for nombre, esperado in (("local", "false"), ("coolify", "${CONTACTO_EN_GRUPO_HABILITADO:-false}")):
            with self.subTest(compose=nombre):
                entornos = {(s, v): x for s, v, x in self._entornos(nombre)}
                self.assertEqual(entornos[("identidad", "CONTACTO_EN_GRUPO_HABILITADO")], esperado)

    def test_comprar_exige_la_segunda_confirmacion_por_omision(self):
        for nombre, esperado in (("local", "true"), ("coolify", "${COMPRA_EXIGIR_SEGUNDO_FACTOR:-true}")):
            valores = {(s, v): x for s, v, x in self._entornos(nombre)}
            with self.subTest(compose=nombre):
                self.assertEqual(valores[("nucleo-financiero", "COMPRA_EXIGIR_SEGUNDO_FACTOR")], esperado)

    def test_push_de_notificaciones_apagado_y_sin_credenciales_por_omision(self):
        # ConfiguracionDePush (#642): interruptor y proveedor con default seguro; las credenciales de FCM sin valor
        # por omision (se cargan en Coolify). Sin esto el compose no las pasaba y el push real no se podia encender.
        credenciales = ("PROYECTO", "CUENTA", "CLAVEPRIVADA")
        pref = "APORTAYA_NOTIFICACIONES_PUSH_"
        local = dict(((s, v), x) for s, v, x in self._entornos("local"))
        coolify = dict(((s, v), x) for s, v, x in self._entornos("coolify"))
        self.assertEqual(local[("notificaciones", pref + "HABILITADO")], "false")
        self.assertEqual(local[("notificaciones", pref + "PROVEEDOR")], "simulado")
        self.assertEqual(coolify[("notificaciones", pref + "HABILITADO")], "${" + pref + "HABILITADO:-false}")
        self.assertEqual(coolify[("notificaciones", pref + "PROVEEDOR")], "${" + pref + "PROVEEDOR:-simulado}")
        for c in credenciales:
            with self.subTest(credencial=c):
                self.assertIsNone(local[("notificaciones", pref + "FCM_" + c)])
                self.assertEqual(coolify[("notificaciones", pref + "FCM_" + c)], "${" + pref + "FCM_" + c + ":-}")
        for nombre in ("local", "coolify"):
            otros = [s for s, v, _ in self._entornos(nombre) if v.startswith(pref) and s != "notificaciones"]
            self.assertEqual(otros, [], nombre)

    def test_grupos_declara_su_cuenta_de_servicio_sin_valor_por_omision_y_el_runbook_la_documenta(self):
        # F1.L4.M19 (dec11 lote8): grupos busca por telefono con su cuenta de servicio; sin GRUPOS_SERVICIO_CLAVE esa
        # busqueda falla cerrada. Tiene que estar declarada en el compose de Coolify, SIN valor por omision (vacia, que
        # la carga quien opera el entorno) y documentada en despliegue/TEST.md.
        local = dict(((s, v), x) for s, v, x in self._entornos("local"))
        coolify = dict(((s, v), x) for s, v, x in self._entornos("coolify"))
        for variable in ("GRUPOS_SERVICIO_TELEFONO", "GRUPOS_SERVICIO_CLAVE", "GRUPOS_SERVICIO_TOTP_SEMILLA"):
            with self.subTest(variable=variable):
                self.assertIn(("grupos", variable), coolify)
                self.assertEqual(coolify[("grupos", variable)], "${" + variable + ":-}")
                self.assertIsNone(local[("grupos", variable)])
                self.assertIn(variable, (RAIZ / "despliegue" / "TEST.md").read_text(encoding="utf-8"))
        publicado = yaml.safe_load((RAIZ / "docker-compose.coolify.yml").read_text(encoding="utf-8"))
        self.assertEqual(publicado["services"]["grupos"]["environment"]["GRUPOS_SERVICIO_CLAVE"], "${GRUPOS_SERVICIO_CLAVE:-}")

    def test_grafana_y_alarmas_solo_en_lo_desplegado_cerrados_y_sin_secretos_por_omision(self):
        # E6: Grafana sin anonimo, atado a la propia maquina, y sin clave no arranca; el evaluador entra a la base solo
        # con su rol de lectura. Ningun secreto con valor por omision, y todos documentados en TEST.md.
        texto = (RAIZ / "docker-compose.coolify.yml").read_text(encoding="utf-8")
        servicios = yaml.safe_load(texto)["services"]
        grafana, alarmas = servicios["grafana"], servicios["alarmas"]
        self.assertEqual(grafana["ports"], ["127.0.0.1:${GRAFANA_PUERTO_LOCAL:-3310}:3000"])
        self.assertEqual(str(grafana["environment"]["GF_AUTH_ANONYMOUS_ENABLED"]).lower(), "false")
        self.assertEqual(str(grafana["environment"]["GF_USERS_ALLOW_SIGN_UP"]).lower(), "false")
        self.assertNotIn(":-", grafana["environment"]["GF_SECURITY_ADMIN_PASSWORD"])
        self.assertNotIn("ports", alarmas)
        self.assertEqual(alarmas["environment"]["PGUSER"], "rol_alarmas")
        guia = (RAIZ / "despliegue" / "TEST.md").read_text(encoding="utf-8")
        for variable in ("GRAFANA_ADMIN_PASSWORD", "ALARMAS_BD_CLAVE", "ALARMAS_SERVICIO_TELEFONO", "ALARMAS_SERVICIO_CLAVE",
                         "ALARMAS_SERVICIO_TOTP_SEMILLA", "TABLEROS_URL"):
            with self.subTest(variable=variable):
                self.assertIn(variable, guia)
                self.assertNotRegex(texto, r"\$\{" + variable + r":-(?!\}|http://localhost)")


class CuentasDeServicioTest(unittest.TestCase):
    """Condicion 57 del pase: desplegado, ningun servicio arranca sin su cuenta de servicio. Sin ella arrancaba sano y fallaba despues
    (kyc: Cumplimiento no podia aprobar a nadie)."""

    # Su cuenta solo hace falta si se prenden las consultas: lo exige ConfiguracionDeConsultas, no esta guardia.
    CON_REGLA_PROPIA = {"notificaciones"}

    @classmethod
    def setUpClass(cls):
        subprocess.run([sys.executable, str(RAIZ / "scripts/generar_compose.py"), "--coolify"], check=True, capture_output=True)
        cls.servicios = yaml.safe_load(gc.SALIDA_DESPLEGADO.read_text(encoding="utf-8"))["services"]
        cls.con_cuenta = {}
        for java in (RAIZ / "servicios").glob("*/src/main/java/**/*.java"):
            texto = java.read_text(encoding="utf-8")
            if "CredencialDeServicioConfigurada.de(" in texto:
                cls.con_cuenta[java.relative_to(RAIZ / "servicios").parts[0]] = texto

    def test_todos_la_exigen_en_el_desplegado(self):
        exigidos = set(self.con_cuenta) - self.CON_REGLA_PROPIA
        self.assertGreaterEqual(len(exigidos), 11)
        for servicio in sorted(exigidos):
            with self.subTest(servicio=servicio):
                self.assertRegex(self.con_cuenta[servicio], r"semilla,\s*obligatoria\)", "no pasa `obligatoria`")
                entorno = self.servicios[servicio]["environment"]
                self.assertEqual(entorno.get("EXIGIR_CUENTA_DE_SERVICIO"), "${EXIGIR_CUENTA_DE_SERVICIO:-true}")
                prefijo = servicio.upper().replace("-", "_") + "_SERVICIO_"
                for variable in ("TELEFONO", "CLAVE", "TOTP_SEMILLA"):
                    self.assertIn(prefijo + variable, entorno)


class GuionDeCuentasDeServicioTest(unittest.TestCase):
    def test_el_guion_que_crea_las_cuentas_conoce_todas_las_que_pide_el_compose(self):
        # Paso con aportes: el compose pedia su cuenta, nadie la creaba y el servicio no arrancaba.
        compose = (RAIZ / "docker-compose.coolify.yml").read_text(encoding="utf-8")
        pedidas = set(re.findall(r"\$\{([A-Z_]+)_SERVICIO_TELEFONO", compose))
        guion = (RAIZ / "despliegue/ensayos/aprovisionar_cuentas_servicio_test.sh").read_text(encoding="utf-8")
        cuentas = re.findall(r'^    ([a-z-]+)\)\s+echo "(SVC[A-Z]+) (\+591\d{8}) ([A-Z_]+) (SERVICIO_[A-Z_]+)"', guion, re.M)
        self.assertGreaterEqual(len(pedidas), 11)
        self.assertEqual(pedidas - {c[3] for c in cuentas}, set())
        for columna in range(5):
            valores = [c[columna] for c in cuentas]
            self.assertEqual(len(valores), len(set(valores)), f"repetido en la columna {columna}")
        por_omision = re.search(r"^POR_OMISION=\(([^)]*)\)", guion, re.M).group(1).split()
        self.assertEqual({c[0] for c in cuentas if c[3] in pedidas} - set(por_omision), set())
        self.assertTrue(all(len(c[1]) <= 12 for c in cuentas))
        # --comprobar pide un token por cada cuenta que el compose entrega: ni una menos, ni una que nadie recibe.
        sin_variables = re.search(r"^SIN_VARIABLES=\(([^)]*)\)", guion, re.M).group(1).split()
        self.assertEqual(set(sin_variables), {c[0] for c in cuentas if c[3] not in pedidas})


class MemoriaDeIdentidadTest(unittest.TestCase):
    def test_java_deja_lugar_para_el_calculo_de_las_claves(self):
        # El calculo usa 64 MB por ingreso, fuera de Java. Tienen que entrar tantos como conexiones hay, mas lo que Java usa aparte.
        servicio = yaml.safe_load((RAIZ / "docker-compose.coolify.yml").read_text(encoding="utf-8"))["services"]["identidad"]
        memoria = int(servicio["mem_limit"].removesuffix("m"))
        porcentaje = int(servicio["environment"]["JDK_JAVA_OPTIONS"].removeprefix("-XX:MaxRAMPercentage="))
        a_la_vez = int(servicio["environment"]["SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE"])
        self.assertGreaterEqual(memoria * (100 - porcentaje) // 100, a_la_vez * 64 + 200)


class GrafanaPublicoTest(unittest.TestCase):
    """El Grafana que se puede publicar no comparte datos ni red con el stack: con el volumen del otro, entraria su cuenta."""

    def test_no_comparte_volumen_ni_red_interna(self):
        publico = yaml.safe_load((RAIZ / "despliegue/coolify/grafana.yml").read_text(encoding="utf-8"))
        propios = {v["name"] for v in publico["volumes"].values()}
        self.assertTrue(propios)
        for ruta in ("docker-compose.coolify.yml", "despliegue/observabilidad/compose.yml", "despliegue/compose/base.yml"):
            ajeno = yaml.safe_load((RAIZ / ruta).read_text(encoding="utf-8"))
            nombres = {(v or {}).get("name") for v in (ajeno.get("volumes") or {}).values()}
            self.assertFalse(propios & nombres, ruta)
        self.assertNotIn("aportaya-interna", {(r or {}).get("name") for r in publico["networks"].values()})
        self.assertNotIn("publica", publico["services"]["grafana"]["networks"])
        for servicio in publico["services"].values():
            self.assertNotIn("ports", servicio)


class CuentasDelAlmacenTest(unittest.TestCase):
    """Condicion 117: cada servicio entra al almacen de archivos con su cuenta, sin caer a la de otro."""

    def test_correcto_cada_servicio_con_la_suya_y_la_principal_con_nadie(self):
        servicios = yaml.safe_load((RAIZ / "docker-compose.coolify.yml").read_text(encoding="utf-8"))["services"]
        usan = {n: s["environment"] for n, s in servicios.items() if "ARCHIVOS_URL" in (s.get("environment") or {})}
        self.assertEqual(sorted(usan), ["conversaciones", "erp", "identidad", "kyc", "publicidad"])
        for nombre, ambiente in usan.items():
            for que in ("USUARIO", "CLAVE"):
                self.assertEqual(ambiente[f"ARCHIVOS_{que}"], "${" + f"{nombre.upper()}_ARCHIVOS_{que}" + "}")

    def test_limite_un_nombre_con_guion_y_una_variable_que_no_es_de_cuenta(self):
        self.assertEqual(gc.cuenta_del_almacen("nucleo-financiero", "ARCHIVOS_CLAVE"), "${NUCLEO_FINANCIERO_ARCHIVOS_CLAVE}")
        self.assertIsNone(gc.cuenta_del_almacen("kyc", "ARCHIVOS_URL"))

    def test_invalido_un_servicio_del_compose_que_el_guion_no_conoce(self):
        guion = (RAIZ / "despliegue/host/cuentas-del-almacen.sh").read_text(encoding="utf-8")
        conocidos = {c.split(":")[0] for c in re.search(r'^CUENTAS="([^"]*)"', guion, re.M).group(1).split()}
        pedidos = set(re.findall(r"\$\{([A-Z_]+)_ARCHIVOS_CLAVE", (RAIZ / "docker-compose.coolify.yml").read_text(encoding="utf-8")))
        self.assertEqual({c.upper().replace("-", "_") for c in conocidos}, pedidos)


class InfraDelHostTest(unittest.TestCase):
    """despliegue/host/infra-compose.yml: versionada, sin secretos, con reinicio y healthcheck en todo (N2)."""

    INFRA = RAIZ / "despliegue/host/infra-compose.yml"

    def _leer(self, ruta):
        return yaml.safe_load(ruta.read_text(encoding="utf-8"))

    def test_correcto_la_infra_versionada_pasa_el_control(self):
        self.assertEqual(vi.fallos(self._leer(self.INFRA)), [])
        self.assertEqual(set(self._leer(self.INFRA)["services"]), {"postgres", "pgbouncer", "minio", "redis", "kafka"})

    def test_invalido_falta_reinicio_o_healthcheck(self):
        for clave, valor, esperado in (("restart", None, "restart"), ("restart", "no", "restart"),
                                       ("restart", "always", "restart"), ("healthcheck", None, "healthcheck"),
                                       ("healthcheck", {"test": ["NONE"]}, "healthcheck"),
                                       ("healthcheck", {"disable": True, "test": "x"}, "healthcheck")):
            with self.subTest(clave=clave, valor=valor):
                doc = self._leer(self.INFRA)
                doc["services"]["kafka"][clave] = valor
                encontrados = vi.fallos(doc)
                self.assertEqual(len(encontrados), 1, encontrados)
                self.assertIn("kafka", encontrados[0])
                self.assertIn(esperado, encontrados[0])

    def test_limite_un_compose_vacio_tambien_falla(self):
        self.assertEqual(len(vi.fallos({})), 1)
        self.assertEqual(len(vi.fallos(None)), 1)

    def test_ningun_servicio_del_stack_en_la_red_compartida_del_servidor(self):
        """En `coolify` conviven otras aplicaciones con los mismos nombres: el gateway resolvia `erp` a una ajena."""
        stack = self._leer(RAIZ / "docker-compose.coolify.yml")
        compartidas = {n for n, v in stack["networks"].items() if (v or {}).get("name") == "coolify"}
        self.assertEqual(compartidas, set())
        self.assertEqual(stack["services"]["gateway"]["networks"], ["interna"])

    def test_sin_secretos_ni_puertos_publicados(self):
        for nombre, servicio in self._leer(self.INFRA)["services"].items():
            self.assertNotIn("ports", servicio, nombre)
            for variable, valor in (servicio.get("environment") or {}).items():
                if any(t in variable for t in ("PASSWORD", "CLAVE", "SECRET", "TOKEN", "USER")) and variable != "AUTH_QUERY":
                    self.assertRegex(valor, r"^\$\{[A-Z_]+:\?.*\}$", f"{nombre}.{variable}")

    def test_el_vigia_vigila_exactamente_los_servicios_permanentes_del_compose_desplegado(self):
        guion = (RAIZ / "despliegue/host/vigia.sh").read_text(encoding="utf-8")
        lista = re.search(r"SERVICIOS=\$\{VIGIA_SERVICIOS:-([^}]*)\}", guion).group(1).split()
        publicado = self._leer(RAIZ / "docker-compose.coolify.yml")["services"]
        permanentes = {n for n, v in publicado.items() if v.get("restart") == "unless-stopped"}
        no_vigilados = permanentes - set(lista)
        fronts = {"backoffice", "web", "movil-web", "portal-socios"}
        self.assertEqual(no_vigilados - fronts, set())
        self.assertEqual(set(lista) - permanentes, set())

    def test_el_healthcheck_de_kafka_es_el_mismo_en_los_tres_archivos_y_no_levanta_una_jvm(self):
        rutas = ("despliegue/compose/base.yml", "despliegue/ensayos/arranque/infra.yml", "despliegue/host/infra-compose.yml")
        pruebas = [self._leer(RAIZ / r)["services"]["kafka"]["healthcheck"]["test"] for r in rutas]
        self.assertEqual(pruebas[0], pruebas[1])
        self.assertEqual(pruebas[0], pruebas[2])
        self.assertNotIn("kafka-broker-api-versions", pruebas[0][-1])
        for r in rutas:
            kafka = self._leer(RAIZ / r)["services"]["kafka"]
            self.assertIn("mem_limit", kafka, r)
            self.assertIn("KAFKA_HEAP_OPTS", kafka["environment"], r)


def sin_esperar_al_esquema(compose):
    """Servicios que entran a la base y no esperan a que el esquema termine de aplicarse."""
    marcas = ("PGHOST", "jdbc:postgresql", "psql")
    return sorted(
        nombre for nombre, s in compose["services"].items()
        if nombre != "esquema"
        and any(m in str([s.get("environment"), s.get("entrypoint"), s.get("command")]) for m in marcas)
        and ((s.get("depends_on") or {}).get("esquema") or {}).get("condition") != "service_completed_successfully"
    )


class EsperaAlEsquemaTest(unittest.TestCase):
    """TEST 2026-12-30: `alarmas` leia la base mientras `esquema` la alteraba; deadlock y despliegue fallido."""

    def test_correcto_todo_el_que_entra_a_la_base_espera_al_esquema(self):
        compose = yaml.safe_load((RAIZ / "docker-compose.coolify.yml").read_text(encoding="utf-8"))
        self.assertIn("alarmas", compose["services"])
        self.assertEqual(sin_esperar_al_esquema(compose), [])

    def test_limite_quien_no_entra_a_la_base_o_es_el_esquema_no_tiene_que_esperar(self):
        compose = {"services": {"esquema": {"environment": {"PGHOST": "postgres"}}, "gateway": {"environment": None}}}
        self.assertEqual(sin_esperar_al_esquema(compose), [])

    def test_invalido_sin_dependencia_o_sin_esperar_a_que_termine(self):
        compose = {"services": {
            "alarmas": {"environment": {"PGHOST": "postgres"}},
            "java": {"environment": ["SPRING_DATASOURCE_URL=jdbc:postgresql://p/x"],
                     "depends_on": {"esquema": {"condition": "service_started"}}},
            "guion": {"entrypoint": ["x", "--psql", "psql"]},
        }}
        self.assertEqual(sin_esperar_al_esquema(compose), ["alarmas", "guion", "java"])



class TestRecolectorNoGuardaLoQuePrometheusDescarta(unittest.TestCase):
    """El recolector retiene cada serie en memoria: su filtro y el descarte de Prometheus tienen que acompañarse."""

    def setUp(self):
        leer = lambda n: yaml.safe_load((RAIZ / "despliegue" / "observabilidad" / n).read_text(encoding="utf-8"))
        recolector = leer("otel-collector.coolify.yml")
        self.pasos = recolector["service"]["pipelines"]["metrics"]["processors"]
        self.patrones = [re.compile(re.search(r'IsMatch\(name, "(.*)"\)', c).group(1).replace("\\\\", "\\"))
                         for c in recolector["processors"]["filter/sin_uso"]["metrics"]["metric"]]
        trabajo = leer("prometheus.yml")["scrape_configs"][0]
        self.descarta = re.compile(trabajo["metric_relabel_configs"][0]["regex"])

    def filtrada(self, nombre):
        return any(p.search(nombre) for p in self.patrones)

    def test_correcto_el_filtro_esta_en_el_camino_de_las_metricas(self):
        self.assertEqual(self.pasos.index("filter/sin_uso"), 1)

    def test_limite_todo_lo_que_filtra_prometheus_tambien_lo_descarta(self):
        for otlp in ["spring.security.filterchains", "kafka.consumer.fetch.manager.records.lead.min",
                     "kafka.consumer.coordinator.rebalance.total", "kafka.consumer.io.waittime.total",
                     "kafka.app.info.start.time.ms", "tomcat.sessions.created", "jvm.buffer.count"]:
            self.assertTrue(self.filtrada(otlp), otlp)
            self.assertIsNotNone(self.descarta.fullmatch(otlp.replace(".", "_")), otlp)
        self.assertIsNotNone(self.descarta.fullmatch("http_server_requests_active_milliseconds_bucket"))

    def test_invalido_no_filtra_lo_que_usan_tableros_y_alarmas(self):
        for otlp in ["http.server.requests", "aportaya.outbox.pendientes", "jvm.memory.used", "jvm.gc.pause",
                     "kafka.consumer.fetch.manager.records.lag.max", "hikaricp.connections.pending"]:
            self.assertFalse(self.filtrada(otlp), otlp)


if __name__ == "__main__":
    unittest.main(verbosity=2)
