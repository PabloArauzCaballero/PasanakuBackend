#!/usr/bin/env python3
"""Pruebas del modo continuo de las alarmas: python3 despliegue/alertas/test_avisos.py (E6).

Correcto, limite e invalido del contrato con identidad y notificaciones, contra dobles HTTP declarados (regla 65).
"""
import base64
import http.server
import json
import pathlib
import sys
import threading
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import avisos  # noqa: E402
import evaluar_alarmas as ev  # noqa: E402

REGLA = {"id": "ALR-99", "nombre": "cola_de_prueba", "severidad": "ALTA", "aviso": "Algo se detuvo.", "enlace": "/sistemas/outbox",
         "responsable_rol": "SYSTEMS_ADMIN", "escalamiento_rol": "ADMIN_PLATAFORMA"}
CONFIG = {"apto_produccion": False, "reglas": [REGLA]}


class CampanaFalsa:
    def __init__(self):
        self.recibidos, self.caida = [], False

    def avisar(self, *aviso):
        if self.caida:
            raise avisos.NoEntregado("caida")
        self.recibidos.append(aviso)


class VueltaTest(unittest.TestCase):
    def setUp(self):
        self.campana, self.estado = CampanaFalsa(), {}

    def vuelta(self, conteo):
        def contar(_):
            if isinstance(conteo, Exception):
                raise conteo
            return conteo
        return avisos.vuelta(CONFIG, self.estado, contar, self.campana)

    def test_correcto_avisa_una_vez_a_cada_rol_y_despues_que_se_resolvio(self):
        for _ in range(3):
            self.assertEqual(self.vuelta(2), [])
        self.assertEqual([a[0] for a in self.campana.recibidos], ["SYSTEMS_ADMIN", "ADMIN_PLATAFORMA"])
        self.assertIn("provisorio", self.campana.recibidos[0][2])
        self.vuelta(0)
        self.vuelta(0)
        self.assertEqual([a[1] for a in self.campana.recibidos[2:]], ["Resuelta: cola de prueba"] * 2)
        self.assertEqual(self.estado, {})

    def test_limite_si_la_campana_esta_caida_reintenta_con_la_misma_clave(self):
        self.campana.caida = True
        self.assertEqual(len(self.vuelta(1)), 2)
        desde = self.estado["ALR-99"]["desde"]
        self.campana.caida = False
        self.estado = json.loads(json.dumps(self.estado))  # como si el proceso se hubiera reiniciado
        self.assertEqual(self.vuelta(1), [])
        self.assertEqual(self.estado["ALR-99"]["desde"], desde)
        self.assertEqual(len({a[4] for a in self.campana.recibidos}), 2)

    def test_limite_dos_episodios_de_la_misma_alarma_son_avisos_distintos(self):
        self.vuelta(1), self.vuelta(0), self.vuelta(1)
        self.assertEqual(len({a[4] for a in self.campana.recibidos}), 6)

    def test_invalido_no_poder_evaluar_no_es_resuelta_ni_silencio(self):
        self.vuelta(1)
        problemas = self.vuelta(ev.ErrorDeEjecucion("sin base"))
        self.assertIn("no se pudo evaluar", problemas[0])
        self.assertEqual(self.estado["ALR-99"]["tipo"], "disparada")
        self.assertEqual(len(self.campana.recibidos), 2)

    def test_limite_lo_que_nadie_supo_no_se_anuncia_como_resuelto(self):
        self.campana.caida = True
        self.vuelta(1)
        self.campana.caida = False
        self.vuelta(0)
        self.assertEqual(self.campana.recibidos, [])
        self.assertEqual(self.estado, {})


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
