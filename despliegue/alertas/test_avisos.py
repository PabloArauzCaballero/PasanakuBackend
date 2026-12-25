#!/usr/bin/env python3
"""Pruebas del modo continuo de las alarmas: python3 despliegue/alertas/test_avisos.py (E6).

Correcto, limite e invalido del contrato con identidad y notificaciones, contra dobles HTTP declarados (regla 65).
"""
import base64
import datetime
import http.server
import json
import pathlib
import sys
import tempfile
import threading
import unittest

import yaml

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import avisos  # noqa: E402
import evaluar_alarmas as ev  # noqa: E402

REGLA = {"id": "ALR-99", "nombre": "cola_de_prueba", "severidad": "ALTA", "aviso": "Algo se detuvo.", "enlace": "/sistemas/outbox",
         "responsable_rol": "SYSTEMS_ADMIN", "escalamiento_rol": "ADMIN_PLATAFORMA"}
CONFIG = {"apto_produccion": False, "reglas": [REGLA], "avisos": yaml.safe_load(ev.REGLAS.read_text(encoding="utf-8"))["avisos"]}


class CampanaFalsa:
    def __init__(self):
        self.recibidos, self.caida = [], False

    def avisar(self, *aviso):
        if self.caida:
            raise avisos.NoEntregado("caida")
        self.recibidos.append(aviso)


class VueltaTest(unittest.TestCase):
    """Un minuto por vuelta, con reloj propio y los limites reales de reglas.yml."""

    def setUp(self):
        self.campana, self.estado = CampanaFalsa(), {}
        self.hora = datetime.datetime(2026, 1, 1, tzinfo=datetime.timezone.utc)

    def vuelta(self, conteo, veces=1):
        def contar(_):
            if isinstance(conteo, Exception):
                raise conteo
            return conteo
        for _ in range(veces):
            self.hora += datetime.timedelta(minutes=1)
            problemas = avisos.vuelta(CONFIG, self.estado, contar, self.campana, lambda: self.hora)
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

    def test_limite_una_sola_lectura_no_avisa_y_la_segunda_si(self):
        self.vuelta(1), self.vuelta(0, 20)
        self.assertEqual(self.campana.recibidos, [])
        self.vuelta(1), self.vuelta(0, 3), self.vuelta(1)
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


class CampanaHttpTest(unittest.TestCase):
    """El doble de identidad y notificaciones: solo cambia quien contesta, el pedido es el real."""

    def setUp(self):
        prueba = self
        self.pedidos, self.ingreso, self.aviso = [], 200, 201

        class Doble(http.server.BaseHTTPRequestHandler):
            def do_POST(self):
                cuerpo = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
                prueba.pedidos.append((self.path, dict(self.headers), cuerpo))
                es_ingreso = self.path == "/sesiones"
                carga = base64.urlsafe_b64encode(b'{"exp": 1000900}').decode().rstrip("=")
                salida = json.dumps({"tokenAcceso": f"x.{carga}.y"} if es_ingreso else {"id": "1"}).encode()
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
