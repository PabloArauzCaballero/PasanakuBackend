#!/usr/bin/env python3
"""
Pruebas de verificar_criterios.py: el CU se identifica por su numero entero.

    python3 -I scripts/test_verificar_criterios.py      (desde la raiz del repo)

Sin dobles del verificador: se apunta SERVICIOS a un arbol temporal con archivos reales.
"""

import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import codigos_de_error as ce  # noqa: E402
import verificar_criterios as vc  # noqa: E402


def _escribir(base, rel, texto):
    p = base / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(texto, encoding="utf-8")


class CuPorNumeroEntero(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.base = pathlib.Path(self.tmp.name)
        self.original = vc.SERVICIOS
        vc.SERVICIOS = self.base
        t = "svc/src/test/java/x/"
        _escribir(self.base, t + "CU14PagarTest.java", '@DisplayName("del catorce")')
        _escribir(self.base, t + "CU148BilleteraTest.java", '@DisplayName("del ciento cuarenta y ocho")')
        _escribir(self.base, "svc/src/main/java/x/CU148Billetera.java", "class CU148Billetera {}")

    def tearDown(self):
        vc.SERVICIOS = self.original
        self.tmp.cleanup()

    def test_correcto_las_pruebas_del_cu_se_encuentran(self):
        _, nombres, _ = vc.pruebas_de("svc", "14")
        self.assertEqual(nombres, ["del catorce"])

    def test_limite_un_cu_que_empieza_igual_no_se_suma(self):
        _, nombres, _ = vc.pruebas_de("svc", "148")
        self.assertEqual(nombres, ["del ciento cuarenta y ocho"])
        self.assertNotIn("del ciento cuarenta y ocho", vc.pruebas_de("svc", "14")[1])

    def test_invalido_la_clase_de_otro_cu_no_cuenta_como_implementacion(self):
        self.assertIsNone(vc.clase_de_aplicacion("svc", "14"))
        self.assertEqual(vc.clase_de_aplicacion("svc", "148").name, "CU148Billetera.java")


class UnCodigoUnSignificado(unittest.TestCase):
    """Dos ramas tomaron AP-CU13-12 para cosas distintas y git las unio sin choque (2026-12-25)."""

    CONTRATO = "# AP-CU13-12 SEGUNDO_FACTOR_REQUERIDO\n# AP-CU13-11 COMISION_NO_DISPONIBLE\n"
    FICHA = "  SEGUNDO_FACTOR_REQUERIDO: 'AP-CU13-12',\n"

    def test_correcto_el_mismo_nombre_en_los_dos_lados(self):
        self.assertEqual(ce.repetidos(ce.nombres([self.CONTRATO], [self.FICHA]), {}), [])

    def test_limite_un_conocido_pasa_pero_no_con_un_nombre_mas(self):
        vistos = ce.nombres([self.CONTRATO], ["  OTRO_NOMBRE: 'AP-CU13-12',"])
        conocidos = {"AP-CU13-12": ["OTRO_NOMBRE", "SEGUNDO_FACTOR_REQUERIDO"]}
        self.assertEqual(ce.repetidos(vistos, conocidos), [])
        vistos["AP-CU13-12"].add("UN_TERCERO")
        self.assertEqual(len(ce.repetidos(vistos, conocidos)), 1)

    def test_invalido_el_choque_que_paso(self):
        otra_rama = "          # AP-CU13-03 · AP-CU13-12 RECLAMO_DE_OTRA_COMPRA\n"
        fallas = ce.repetidos(ce.nombres([self.CONTRATO + otra_rama], [self.FICHA]), {})
        self.assertEqual(len(fallas), 1)
        self.assertIn("RECLAMO_DE_OTRA_COMPRA, SEGUNDO_FACTOR_REQUERIDO", fallas[0])


if __name__ == "__main__":
    unittest.main(verbosity=2)
