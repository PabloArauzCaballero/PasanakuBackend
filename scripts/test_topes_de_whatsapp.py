#!/usr/bin/env python3
"""Los topes de envio de identidad no pueden superar los de la pasarela (ADR-100): si lo hacen, la que frena es ella,
sin reservar nada para quien solo tiene celular.

    python3 -I scripts/test_topes_de_whatsapp.py
"""

import pathlib
import re
import unittest

R = pathlib.Path(__file__).resolve().parent.parent
NUESTROS = [
    "servicios/identidad/src/main/resources/application.yml",
    "scripts/generar_compose.py",
    "despliegue/compose/servicios.yml",
    "docker-compose.coolify.yml",
]


def de_la_pasarela(nombre: str) -> int:
    texto = (R / "despliegue/coolify/whatsapp.yml").read_text(encoding="utf-8")
    return int(re.search(r'%s:\s*"(\d+)"' % nombre, texto).group(1))


def nuestros(variable: str) -> dict[str, list[int]]:
    """Cada numero con que un archivo declara la variable: `V: "5"`, `${V:5}` o `${V:-5}`."""
    patron = re.compile(r'(?:\$\{%s:-?|%s"?:\s*"?)(\d+)' % (variable, variable))
    return {a: [int(n) for n in patron.findall((R / a).read_text(encoding="utf-8"))] for a in NUESTROS}


class TopesDeWhatsApp(unittest.TestCase):
    def exigir(self, variable: str, tope: int):
        for archivo, valores in nuestros(variable).items():
            self.assertTrue(valores, f"{archivo} no declara {variable}")
            for valor in valores:
                self.assertLessEqual(valor, tope, f"{archivo}: {variable}={valor} supera el tope {tope}")

    def test_el_total_diario_no_supera_el_de_la_pasarela(self):
        self.exigir("IDENTIDAD_WHATSAPP_TOTAL_POR_DIA", de_la_pasarela("BAILEYS_DAILY_CAP"))

    def test_el_total_por_hora_no_supera_el_de_la_pasarela(self):
        self.exigir("IDENTIDAD_WHATSAPP_TOTAL_POR_HORA", de_la_pasarela("BAILEYS_MAX_PER_HOUR"))


if __name__ == "__main__":
    unittest.main()
