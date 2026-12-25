#!/usr/bin/env python3
"""Las reglas de `registrar_esquemas.py` sobre los esquemas escritos a mano.

    python3 -I scripts/test_registrar_esquemas.py
"""
import pathlib
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import registrar_esquemas as re_  # noqa: E402

TEXTO = {"type": "string"}


def esquema(propiedades: dict, obligatorias: list[str]) -> dict:
    return {"properties": propiedades, "required": obligatorias}


class AMano(unittest.TestCase):
    actual = esquema({"id": TEXTO, "monto": TEXTO, "nota": TEXTO}, ["id", "monto"])

    def test_se_conserva_si_cada_sitio_cumple(self):
        self.assertIs(re_.a_mano("x.y", [{"id", "monto"}, {"id", "monto", "nota"}], self.actual), self.actual)

    def test_se_conserva_si_el_codigo_no_dice_las_claves(self):
        self.assertIs(re_.a_mano("x.y", [], self.actual), self.actual)

    def test_rechaza_un_sitio_sin_una_obligatoria(self):
        self.assertIsNone(re_.a_mano("x.y", [{"id"}], self.actual))

    def test_rechaza_un_sitio_con_una_clave_sin_declarar(self):
        self.assertIsNone(re_.a_mano("x.y", [{"id", "monto", "otra"}], self.actual))

    def test_sin_esquema_en_disco_no_inventa_uno(self):
        self.assertIsNone(re_.a_mano("x.y", [{"id"}], None))


class CompletarTipos(unittest.TestCase):
    def test_vale_el_escrito_a_mano_solo_donde_el_codigo_calla(self):
        nuevo = re_.completar_tipos(esquema({"a": {}, "b": TEXTO, "c": {}}, ["a", "b", "c"]),
                                    esquema({"a": {"type": "array"}, "b": {"type": "integer"}, "vieja": TEXTO}, []))
        self.assertEqual(nuevo["properties"], {"a": {"type": "array"}, "b": TEXTO, "c": {}})

    def test_sin_esquema_previo_queda_igual(self):
        self.assertEqual(re_.completar_tipos(esquema({"a": {}}, ["a"]), None)["properties"], {"a": {}})


class EnElRepositorio(unittest.TestCase):
    def test_un_evento_vivo_no_pierde_su_esquema(self):
        """Los de dinero que arman la carga en otra clase: regenerar los borraba."""
        esquemas = re_.extraer()[0]
        for tipo in ("entregas.desembolso_acreditado", "nucleo_financiero.retencion_liberada", "nucleo_financiero.retencion_ejecutada"):
            self.assertIn(tipo, esquemas)


if __name__ == "__main__":
    unittest.main()
