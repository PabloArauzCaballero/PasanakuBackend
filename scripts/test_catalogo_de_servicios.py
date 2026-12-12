#!/usr/bin/env python3
"""
Pruebas del generador del catálogo de servicios (la ficha que sirve `auditoria` en Sistemas › Servicios y SLO).

    python3 -I scripts/test_catalogo_de_servicios.py      (desde la raíz del repo)

Sin dobles: corren contra los README, los contratos y la ADR-014 reales, que es lo que el catálogo describe.
"""

import pathlib
import re
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import catalogo_de_servicios as cat  # noqa: E402

AUDITORIA_YML = cat.SERVICIOS / "auditoria" / "src" / "main" / "resources" / "application.yml"


class CatalogoDeServiciosTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalogo = cat.construir()
        cls.por_id = {s["id"]: s for s in cls.catalogo["servicios"]}

    def test_un_servicio_por_carpeta_de_servicios(self):
        carpetas = sorted(p.name for p in cat.SERVICIOS.iterdir() if (p / "build.gradle.kts").exists())
        self.assertEqual(sorted(self.por_id), carpetas)

    def test_la_sonda_de_salud_pregunta_a_todos_los_del_catalogo(self):
        lista = re.search(r"^    servicios: (.+)$", AUDITORIA_YML.read_text(encoding="utf-8"), re.M).group(1)
        self.assertEqual(sorted(lista.split(",")), sorted(self.por_id))

    def test_cada_ficha_trae_esquema_rol_prefijos_y_contrato(self):
        for s in self.catalogo["servicios"]:
            with self.subTest(servicio=s["id"]):
                self.assertRegex(s["esquema"], r"^[a-z_]+$")
                self.assertEqual(s["rolDeBase"], f"svc_{s['esquema']}")
                self.assertTrue(s["prefijos"] and all(p.startswith("/") for p in s["prefijos"]))
                self.assertEqual(s["contrato"]["ruta"], f"servicios/{s['id']}/src/main/resources/openapi/{s['id']}.yaml")
                self.assertRegex(s["contrato"]["version"], r"^\d+\.\d+\.\d+$")
                self.assertGreater(s["contrato"]["rutas"], 0)
                self.assertTrue(s["proposito"])

    def test_el_modulo_sale_de_la_adr_y_el_readme_completa_los_posteriores(self):
        self.assertEqual(self.por_id["aportes"]["modulo"], "03 aportes, pagos y QR")
        self.assertEqual(self.por_id["aportes"]["fuentes"]["modulo"], "ADR-014")
        self.assertEqual(self.por_id["inversiones"]["fuentes"]["modulo"], "README.md")
        # kyc no está en ADR-014 ni dice su módulo en el README: queda ausente, no se inventa (A2 del plan).
        self.assertNotIn("modulo", self.por_id["kyc"])

    def test_el_esquema_cae_a_la_configuracion_cuando_el_readme_no_lo_trae(self):
        self.assertEqual(self.por_id["erp"]["esquema"], "erp")
        self.assertEqual(self.por_id["erp"]["fuentes"]["esquema"], "application.yml")
        self.assertEqual(self.por_id["transparencia"]["rolDeBase"], "svc_transparencia")

    def test_el_stack_se_deriva_del_build(self):
        aportes = self.por_id["aportes"]
        self.assertEqual(aportes["lenguaje"], "Java 21")
        self.assertRegex(aportes["stack"][1], r"^Spring Boot 3\.\d+\.\d+$")
        self.assertRegex(aportes["stack"][2], r"^jOOQ \d+\.\d+\.\d+$")
        self.assertIn("Outbox → Kafka", aportes["stack"])

    def test_generar_dos_veces_da_el_mismo_texto(self):
        self.assertEqual(cat.serializar(cat.construir()), cat.serializar(self.catalogo))

    def test_el_json_versionado_esta_al_dia(self):
        self.assertEqual(cat.SALIDA.read_text(encoding="utf-8"), cat.serializar(self.catalogo))


if __name__ == "__main__":
    unittest.main(verbosity=2)
