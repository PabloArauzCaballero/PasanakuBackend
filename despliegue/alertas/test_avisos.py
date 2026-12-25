#!/usr/bin/env python3
"""Pruebas del modo continuo de las alarmas: python3 despliegue/alertas/test_avisos.py (E6).

Correcto, limite e invalido del contrato con identidad y notificaciones, contra dobles HTTP declarados (regla 65).
"""
import base64
import datetime
import http.server
import json
import os
import pathlib
import sys
import tempfile
import threading
import unittest
import unittest.mock

import yaml

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import avisos  # noqa: E402
import evaluar_alarmas as ev  # noqa: E402

REGLA = {"id": "ALR-99", "nombre": "cola_de_prueba", "severidad": "ALTA", "aviso": "Algo se detuvo.", "enlace": "/sistemas/outbox",
         "responsable_rol": "SYSTEMS_ADMIN", "escalamiento_rol": "ADMIN_PLATAFORMA"}
CONFIG = {"apto_produccion": False, "reglas": [REGLA], "avisos": yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))["avisos"]}


class CampanaFalsa:
    def __init__(self):
        self.recibidos, self.correos, self.caida = [], [], False

    def avisar(self, *aviso):
        if self.caida:
            raise avisos.NoEntregado("caida")
        self.recibidos.append(aviso)

    def correo(self, *aviso):
        if self.caida:
            raise avisos.NoEntregado("caida")
        self.correos.append(aviso)


class VueltaTest(unittest.TestCase):
    """Un minuto por vuelta, con reloj propio y los limites reales de reglas.yml."""

    def setUp(self):
        self.campana, self.estado = CampanaFalsa(), {}
        self.hora = datetime.datetime(2026, 1, 1, tzinfo=datetime.timezone.utc)

    def vuelta(self, conteo, veces=1, config=CONFIG, correo=False):
        def contar(_):
            if isinstance(conteo, Exception):
                raise conteo
            return conteo
        for _ in range(veces):
            self.hora += datetime.timedelta(minutes=1)
            problemas = avisos.vuelta(config, self.estado, contar, self.campana, lambda: self.hora, correo)
        return problemas

    def titulos(self):
        return [a[1].split(":")[0] for a in self.campana.recibidos if a[0] == "SYSTEMS_ADMIN"]

    def test_correcto_avisa_una_vez_a_cada_rol_y_despues_que_se_resolvio(self):
        self.vuelta(2, 5)
        self.assertEqual([a[0] for a in self.campana.recibidos], ["SYSTEMS_ADMIN", "ADMIN_PLATAFORMA"])
        self.assertIn("provisorio", self.campana.recibidos[0][2])
        self.vuelta(0, 9)
        self.assertEqual(self.titulos(), ["Alarma"])
        self.vuelta(0, 80)
        self.assertEqual(self.titulos(), ["Alarma", "Resuelta"])
        self.assertEqual(self.estado["ALR-99"]["tipo"], "en calma")

    CRITICA = CONFIG | {"reglas": [REGLA | {"severidad": "CRITICA"}]}

    def test_limite_la_que_caduca_sola_no_dice_que_volvio_a_la_normalidad(self):
        regla = next(r for r in yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))["reglas"] if r["id"] == "ALR-16")
        titulo, mensaje = avisos.textos(regla, {"tipo": "resuelta"}, True)
        self.assertNotIn("Resuelta", titulo)
        self.assertNotIn("normalidad", mensaje)
        self.assertIn("revisalo igual", mensaje)

    def test_correcto_una_critica_sale_tambien_por_correo_una_vez_y_cuando_se_resuelve(self):
        self.vuelta(2, 5, self.CRITICA, True)
        self.vuelta(0, 80, self.CRITICA, True)
        self.assertEqual([c[0] for c in self.campana.correos], [[{"codigo": "ALR-99", "situacion": "DISPARADA"}], [{"codigo": "ALR-99", "situacion": "RESUELTA"}]])

    def test_limite_por_correo_solo_las_criticas_y_solo_si_esta_encendido(self):
        self.vuelta(2, 5, CONFIG, True)
        self.assertEqual(self.campana.correos, [])
        self.estado.clear()
        self.vuelta(2, 5, self.CRITICA, False)
        self.assertEqual(self.campana.correos, [])
        self.assertEqual(len(self.campana.recibidos), 4)

    def test_invalido_si_el_correo_falla_la_campana_avisa_igual_y_el_correo_se_reintenta_con_la_misma_clave(self):
        claves, correo = [], self.campana.correo

        def falla(*aviso):
            claves.append(aviso[1])
            raise avisos.NoEntregado("identidad respondio 503")

        self.campana.correo = falla
        problemas = self.vuelta(2, 4, self.CRITICA, True)
        self.assertEqual(len(self.campana.recibidos), 2)
        self.assertTrue(problemas)
        self.campana.correo = correo
        self.assertEqual(self.vuelta(2, 3, self.CRITICA, True), [])
        self.assertEqual(len(self.campana.correos), 1)
        self.assertEqual({self.campana.correos[0][1]}, set(claves))

    def test_limite_muchas_criticas_a_la_vez_van_en_un_solo_correo_y_mas_de_veinte_en_dos(self):
        for cuantas, tandas in ((8, [8]), (21, [20, 1])):
            self.estado.clear(), self.campana.correos.clear()
            reglas = [REGLA | {"id": f"ALR-{n}", "severidad": "CRITICA"} for n in range(100, 100 + cuantas)]
            self.vuelta(1, 5, CONFIG | {"reglas": reglas}, True)
            self.assertEqual([len(c[0]) for c in self.campana.correos], tandas)

    def test_limite_por_correo_no_van_los_recordatorios_de_entre_medio(self):
        config = self.CRITICA | {"reglas": [REGLA | {"severidad": "CRITICA", "cuenta_casos": True}]}
        for conteo in (1, 2, 3):
            self.vuelta(conteo, 9 * 60, config, True)
        self.assertGreater(self.titulos().count("Hay casos nuevos"), 1)
        self.assertGreater(self.titulos().count("Sigue sin resolverse"), 1)
        self.assertEqual([c[0][0]["situacion"] for c in self.campana.correos], ["DISPARADA"])
        self.vuelta(3, 3 * 24 * 60, config, True)
        self.assertEqual([c[0][0]["situacion"] for c in self.campana.correos], ["DISPARADA", "SIGUE"])

    def test_limite_una_sola_lectura_no_avisa_y_la_segunda_si(self):
        self.vuelta(1), self.vuelta(0, 20)
        self.assertEqual(self.campana.recibidos, [])
        self.vuelta(1), self.vuelta(0, 3), self.vuelta(1)
        self.assertEqual(self.titulos(), ["Alarma"])

    def test_limite_una_regla_con_su_propio_tiempo_avisa_a_las_quince_y_no_antes(self):
        for rid in ("ALR-33", "ALR-34"):
            regla = next(r for r in yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))["reglas"] if r["id"] == rid)
            config = CONFIG | {"reglas": [REGLA | {"avisos": regla["avisos"]}]}
            self.campana.recibidos.clear(), self.estado.clear()
            self.vuelta(1, 14, config), self.vuelta(0, 1, config), self.vuelta(1, 14, config)
            self.assertEqual(self.campana.recibidos, [], rid)
            self.vuelta(1, 1, config)
            self.assertEqual(self.titulos(), ["Alarma"], rid)

    def test_limite_una_regla_apagada_no_se_evalua_y_al_encenderla_empieza_de_cero(self):
        apagada = CONFIG | {"reglas": [REGLA | {"apagada": "en revision"}]}
        self.vuelta(1, 3)
        self.assertEqual(self.titulos(), ["Alarma"])
        self.assertEqual(self.vuelta(ev.ErrorDeEjecucion("no se tiene que consultar"), 400, apagada), [])
        self.assertEqual(self.titulos(), ["Alarma"])
        self.assertEqual(self.estado, {})
        self.vuelta(1, 1)
        self.assertEqual(self.titulos(), ["Alarma"])
        self.vuelta(1, 1)
        self.assertEqual(self.titulos(), ["Alarma", "Alarma"])

    def test_invalido_no_poder_leer_no_suma_minutos_ni_los_borra(self):
        config = CONFIG | {"reglas": [REGLA | {"avisos": {"vueltas_positivas": 15, "de_las_ultimas": 15}}]}
        self.vuelta(1, 14, config), self.vuelta(ev.ErrorDeEjecucion("base caida"), 30, config)
        self.assertEqual(self.campana.recibidos, [])
        self.vuelta(1, 1, config)
        self.assertEqual(self.titulos(), ["Alarma"])

    def test_limite_una_condicion_que_oscila_no_inunda_la_campana(self):
        # Revision de R3 (P1-2): alternar 0 y 1 cada minuto durante una hora daba 118 avisos.
        for minuto in range(60):
            self.vuelta(minuto % 2)
        self.assertEqual(len(self.campana.recibidos), 2)

    def test_limite_si_vuelve_enseguida_lo_dice_y_exige_mas_calma(self):
        # Oscilacion lenta: 12 minutos mal, 12 bien, durante un dia. Un problema, no sesenta.
        for _ in range(60):
            self.vuelta(1, 12), self.vuelta(0, 12)
        self.assertEqual(self.titulos()[:3], ["Alarma", "Resuelta", "Volvió"])
        self.assertNotIn("Resuelta", self.titulos()[3:])
        self.assertLessEqual(len(self.titulos()), 3 + CONFIG["avisos"]["recordatorios_maximo"])

    def test_limite_sin_atender_se_recuerda_espaciado_y_con_tope(self):
        self.vuelta(1, 48 * 60)
        self.assertEqual(self.titulos(), ["Alarma"] + ["Sigue sin resolverse"] * 6)
        self.assertEqual(len({a[4] for a in self.campana.recibidos}), 14)

    CASOS = CONFIG | {"reglas": [REGLA | {"cuenta_casos": True}]}

    def test_correcto_los_casos_que_se_suman_se_avisan_aunque_haya_otros_abiertos(self):
        # Revision de R3 (#1042): habia 1 desde hacia tres dias y aparecian 3 mas. No se enteraba nadie.
        self.vuelta(1, 3 * 24 * 60, self.CASOS)
        antes = len(self.campana.recibidos)
        self.vuelta(4, 30, self.CASOS)
        nuevos = self.campana.recibidos[antes:]
        self.assertEqual([a[0] for a in nuevos], ["SYSTEMS_ADMIN", "ADMIN_PLATAFORMA"])
        self.assertTrue(nuevos[0][1].startswith("Hay casos nuevos"))
        self.assertIn("Ahora son 4.", nuevos[0][2])
        self.assertEqual(len({a[4] for a in self.campana.recibidos}), len(self.campana.recibidos))
        # Y vuelve a recordarse, con cuantos son.
        self.vuelta(4, 5 * 60, self.CASOS)
        self.assertEqual(self.titulos()[-1], "Sigue sin resolverse")
        self.assertIn("Ahora son 4.", self.campana.recibidos[-1][2])

    def test_limite_cerrar_uno_y_que_aparezca_otro_es_un_caso_nuevo(self):
        self.vuelta(3, 90, self.CASOS), self.vuelta(2, 5, self.CASOS)
        self.assertEqual(self.titulos(), ["Alarma"])
        self.vuelta(3, 5, self.CASOS)
        self.assertEqual(self.titulos(), ["Alarma", "Hay casos nuevos"])

    def test_limite_muchos_casos_seguidos_salen_juntos_y_no_uno_por_minuto(self):
        self.vuelta(1, 2, self.CASOS)
        for n in range(2, 122):
            self.vuelta(n, 1, self.CASOS)
        self.assertEqual(self.titulos(), ["Alarma", "Hay casos nuevos", "Hay casos nuevos"])

    def test_limite_un_caso_nuevo_con_la_campana_caida_se_reintenta_con_la_misma_clave_y_texto(self):
        self.vuelta(1, 90, self.CASOS)
        intentos, avisar = [], self.campana.avisar
        self.campana.avisar = lambda *a: (intentos.append(a), (_ for _ in ()).throw(avisos.NoEntregado("caida")))
        self.vuelta(2, 1, self.CASOS), self.vuelta(5, 1, self.CASOS)
        self.campana.avisar = avisar
        self.vuelta(5, 1, self.CASOS)
        self.assertEqual(set(intentos), set(self.campana.recibidos[-2:]))

    def test_limite_la_que_no_cuenta_casos_no_avisa_porque_suba_el_numero(self):
        self.vuelta(1, 90), self.vuelta(50, 90)
        self.assertEqual(self.titulos(), ["Alarma"])

    def test_invalido_un_estado_guardado_antes_de_contar_casos_no_avisa_de_mas(self):
        self.vuelta(3, 90, self.CASOS)
        del self.estado["ALR-99"]["vistos"]
        self.vuelta(3, 5, self.CASOS)
        self.assertEqual(self.titulos(), ["Alarma"])

    def test_limite_si_la_campana_esta_caida_reintenta_con_la_misma_clave(self):
        self.campana.caida = True
        self.assertEqual(len(self.vuelta(1, 2)), 2)
        desde = self.estado["ALR-99"]["desde"]
        self.campana.caida = False
        self.estado = json.loads(json.dumps(self.estado))  # como si el proceso se hubiera reiniciado
        self.assertEqual(self.vuelta(1), [])
        self.assertEqual(self.estado["ALR-99"]["desde"], desde)
        self.assertEqual(len({a[4] for a in self.campana.recibidos}), 2)

    def test_limite_dos_episodios_separados_son_avisos_distintos(self):
        self.vuelta(1, 2), self.vuelta(0, 90), self.vuelta(1, 2)
        self.assertEqual(self.titulos(), ["Alarma", "Resuelta", "Alarma"])
        self.assertEqual(len({a[4] for a in self.campana.recibidos}), 6)

    def test_invalido_no_poder_evaluar_no_es_resuelta_ni_silencio(self):
        self.vuelta(1, 2)
        problemas = self.vuelta(ev.ErrorDeEjecucion("sin base"), 30)
        self.assertIn("no se pudo evaluar", problemas[0])
        self.assertEqual(self.estado["ALR-99"]["tipo"], "disparada")
        self.assertEqual(len(self.campana.recibidos), 2)

    def test_limite_lo_que_nadie_supo_no_se_anuncia_como_resuelto(self):
        self.campana.caida = True
        self.vuelta(1, 2)
        self.vuelta(0, 10)
        self.campana.caida = False
        self.vuelta(0, 5)
        self.assertEqual(self.campana.recibidos, [])


class EstadoGuardadoTest(unittest.TestCase):
    def setUp(self):
        carpeta = tempfile.TemporaryDirectory()
        self.addCleanup(carpeta.cleanup)
        self.archivo = pathlib.Path(carpeta.name) / "alarmas.json"

    def test_correcto_lo_guardado_se_lee_igual(self):
        self.assertEqual(avisos.leer(self.archivo), {})
        avisos.guardar(self.archivo, {"ALR-99": {"tipo": "en calma"}})
        self.assertEqual(avisos.leer(self.archivo), {"ALR-99": {"tipo": "en calma"}})

    def test_invalido_un_estado_viejo_o_danado_no_deja_mudo_al_evaluador(self):
        for texto in ('{"ALR-99": {"tipo": "disparada", "desde": "2026-01-01T00:00:00+00:00", "avisados": []}}', '{"version": 2', "[]", ""):
            self.archivo.write_text(texto, encoding="utf-8")
            self.assertEqual(avisos.leer(self.archivo), {})


class ServiciosEsperadosTest(unittest.TestCase):
    def test_correcto_la_consulta_nombra_a_todos_los_servicios(self):
        config = yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))
        regla = next(r for r in config["reglas"] if r["id"] == "ALR-07")
        consulta = ev.promql_de(regla, config)
        self.assertNotIn("@", consulta)
        for esquema in config["outbox"]["esquemas"]:
            self.assertIn(f'"{esquema.replace("_", "-")}"', consulta)


class SinMedidaTest(unittest.TestCase):
    """`requiere`: si el servicio que mide esta caido no se sabe nada, y no saber no es estar resuelto."""

    REGLA = {"fuente": "prometheus", "detector": "detector", "requiere": "medida"}

    def contar(self, medida, detector):
        real = ev.consultar_prometheus
        self.addCleanup(setattr, ev, "consultar_prometheus", real)
        ev.consultar_prometheus = lambda url, promql, parametros: {"medida": medida, "detector": detector}[promql]
        return ev.contar(None, "http://prometheus", self.REGLA, {}, {})

    def test_correcto_con_medida_cuenta_lo_que_dice_el_detector(self):
        self.assertEqual(self.contar(1, 2), 2)
        self.assertEqual(self.contar(1, 0), 0)

    def test_limite_sin_medida_no_es_cero(self):
        self.assertIsNone(self.contar(0, 0))

    def test_limite_sin_medida_una_alarma_disparada_sigue_disparada(self):
        t = datetime.datetime(2026, 12, 25, tzinfo=datetime.timezone.utc)
        limites = yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))["avisos"]
        a = None
        for _ in range(3):
            a = avisos.transicion(a, 2, limites, t)
            a |= {"para": ["TESORERIA"], "avisados": ["TESORERIA"], "supieron": ["TESORERIA"]}
        self.assertEqual(a["tipo"], "disparada")
        for _ in range(200):
            a = avisos.transicion(a, None, limites, t)
        self.assertEqual(a["tipo"], "disparada")


class CampanaHttpTest(unittest.TestCase):
    """El doble de identidad y notificaciones: solo cambia quien contesta, el pedido es el real."""

    def setUp(self):
        prueba = self
        self.pedidos, self.ingreso, self.aviso, self.codigo = [], 200, 201, ""

        class Doble(http.server.BaseHTTPRequestHandler):
            def do_POST(self):
                cuerpo = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
                prueba.pedidos.append((self.path, dict(self.headers), cuerpo))
                es_ingreso = self.path == "/sesiones"
                carga = base64.urlsafe_b64encode(b'{"exp": 1000900}').decode().rstrip("=")
                salida = json.dumps({"tokenAcceso": f"x.{carga}.y"} if es_ingreso else {"id": "1", "codigo": prueba.codigo}).encode()
                self.send_response(prueba.ingreso if es_ingreso else prueba.aviso)
                self.end_headers()
                self.wfile.write(salida)

            def log_message(self, *_):
                pass

        self.servidor = http.server.HTTPServer(("127.0.0.1", 0), Doble)
        threading.Thread(target=self.servidor.serve_forever, daemon=True).start()
        self.addCleanup(self.servidor.server_close)
        self.addCleanup(self.servidor.shutdown)
        self.hora = 1000000
        url = f"http://127.0.0.1:{self.servidor.server_port}"
        self.campana = avisos.Campana(url, url, "+59100000000", "clave-de-prueba", "GEZDGNBVGY3TQOJQ", lambda: self.hora)

    def avisar(self):
        self.campana.avisar("TESORERIA", "t", "m", "/tablero", "00000000-0000-5000-8000-000000000001")

    def test_correcto_reusa_la_sesion_y_manda_la_clave(self):
        self.avisar(), self.avisar()
        self.assertEqual([p[0] for p in self.pedidos], ["/sesiones"] + ["/notificaciones/avisos-internos"] * 2)
        self.assertEqual(self.pedidos[1][1]["Idempotency-Key"], "00000000-0000-5000-8000-000000000001")
        self.assertEqual(self.pedidos[1][2]["tipo"], "ALERTA")

    def test_limite_renueva_antes_de_vencer(self):
        self.avisar()
        self.hora = 1000900 - 89
        self.avisar()
        self.assertEqual([p[0] for p in self.pedidos].count("/sesiones"), 2)

    def test_invalido_un_ingreso_rechazado_no_se_repite_en_cada_vuelta(self):
        self.ingreso = 401
        for _ in range(3):
            with self.assertRaises(avisos.NoEntregado) as fallo:
                self.avisar()
            self.assertNotIn("clave-de-prueba", str(fallo.exception))
        self.assertEqual(len(self.pedidos), 1)
        self.hora += avisos.ESPERA_TRAS_RECHAZO
        self.ingreso = 200
        self.avisar()

    def test_invalido_un_rechazo_de_notificaciones_no_cuenta_como_entregado(self):
        self.aviso = 503
        with self.assertRaises(avisos.NoEntregado):
            self.avisar()


    def test_correcto_la_senal_de_vida_va_con_la_sesion_y_sin_datos(self):
        self.aviso = 204
        self.campana.senal()
        ruta, cabeceras, cuerpo = self.pedidos[-1]
        self.assertEqual((ruta, cuerpo), ("/notificaciones/alarmas/senal", {}))
        self.assertTrue(cabeceras["Authorization"].startswith("Bearer "))

    def test_invalido_la_senal_rechazada_no_se_da_por_entregada(self):
        for estado in (401, 403, 503):
            self.aviso = estado
            with self.assertRaises(avisos.NoEntregado):
                self.campana.senal()

    def test_el_correo_manda_la_lista_y_sin_superusuarios_no_cuenta_como_entregado(self):
        self.aviso = 202
        alarmas = [{"codigo": "ALR-33", "situacion": "DISPARADA"}, {"codigo": "ALR-01", "situacion": "RESUELTA"}]
        self.campana.correo(alarmas, "clave")
        ruta, cabeceras, cuerpo = self.pedidos[-1]
        self.assertEqual(ruta, "/identidad/avisos/superusuarios")
        self.assertEqual(cabeceras["Idempotency-Key"], "clave")
        self.assertEqual(cuerpo, {"alarmas": alarmas})
        for self.aviso, self.codigo, dice in ((422, "AP-CU08-19", "ningun superusuario"), (422, "AP-CU08-20", "422 AP-CU08-20"), (429, "AP-LIM-01", "429")):
            with self.assertRaisesRegex(avisos.NoEntregado, dice):
                self.campana.correo(alarmas, "clave")


class PruebaAPedidoTest(unittest.TestCase):
    def test_correcto_suena_en_la_primera_vuelta_y_se_apaga_sola(self):
        regla = next(r for r in yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))["reglas"] if r["id"] == "ALR-43")
        with tempfile.TemporaryDirectory() as d, unittest.mock.patch.dict(os.environ, {"ALARMAS_ESTADO": d}):
            contar = lambda: ev.contar(None, None, regla, {}, {})  # noqa: E731
            self.assertEqual(contar(), 0)
            archivo = pathlib.Path(d) / "prueba"
            archivo.touch()
            self.assertEqual(contar(), 1)
            campana, estado = CampanaFalsa(), {}
            config = CONFIG | {"reglas": [regla]}
            avisos.vuelta(config, estado, lambda r: contar(), campana, correo=True)
            self.assertEqual([a[0] for a in campana.recibidos], ["SYSTEMS_ADMIN", "ADMIN_PLATAFORMA"])
            self.assertIn("Esto es una prueba", campana.recibidos[0][2])
            self.assertEqual(campana.correos[0][0], [{"codigo": "ALR-43", "situacion": "DISPARADA", "prueba": True}])
            os.utime(archivo, (0, 0))
            avisos.vuelta(config, estado, lambda r: contar(), campana, correo=True)
            self.assertEqual(campana.recibidos[2][1:3], ("Dejó de sonar: prueba de alarmas", "Terminó la prueba de las alarmas."))


class TotpTest(unittest.TestCase):
    def test_vector_del_rfc_6238(self):
        semilla = base64.b32encode(b"12345678901234567890").decode()
        self.assertEqual(avisos.totp(semilla, 59), "287082")
        self.assertEqual(avisos.totp(semilla, 1111111109), "081804")


class PrometheusTest(unittest.TestCase):
    def test_invalido_sin_respuesta_es_error_y_no_cero(self):
        with self.assertRaises(ev.ErrorDeEjecucion):
            ev.consultar_prometheus("http://127.0.0.1:1", "up", {})
        regla = {"fuente": "prometheus", "detector": "up"}
        with self.assertRaises(ev.ErrorDeEjecucion):
            ev.contar(None, "http://127.0.0.1:1", regla, {}, {})
        self.assertEqual(ev.contar(None, "http://127.0.0.1:1", regla | {"sin_fuente_dispara": True}, {}, {}), 1)


if __name__ == "__main__":
    unittest.main()
