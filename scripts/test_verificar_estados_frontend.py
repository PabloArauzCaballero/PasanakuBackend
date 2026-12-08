#!/usr/bin/env python3
"""
Pruebas de verificar_estados_frontend.py: la regla 95.2 detecta una pantalla de prueba.

    python3 -I scripts/test_verificar_estados_frontend.py      (desde la raiz del repo)
"""
import pathlib
import sys
import tempfile
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import verificar_estados_frontend as v  # noqa: E402


def _pantalla(base, rel, texto):
    p = pathlib.Path(base) / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(texto, encoding="utf-8")


class EstadosDeLaPantalla(unittest.TestCase):
    def setUp(self):
        self._t = tempfile.TemporaryDirectory()
        self.raiz = pathlib.Path(self._t.name)

    def tearDown(self):
        self._t.cleanup()

    def test_correcto_pantalla_con_organismo_de_estados(self):
        _pantalla(self.raiz, "rutas/a/pantalla-a.ts", "const r = httpResource(() => '/x')\ntemplate: `<ap-estado-de-pantalla [recurso]=\"r\"/>`")
        self.assertEqual(v.estados_sin_resolver(self.raiz), [])

    def test_limite_dominio_y_specs_quedan_exentos_y_sin_resource_no_cuenta(self):
        _pantalla(self.raiz, "rutas/a/dominio/datos.ts", "export const r = httpResource(() => '/x')")
        _pantalla(self.raiz, "rutas/a/pantalla-a.spec.ts", "const r = resource({})")
        _pantalla(self.raiz, "rutas/a/pantalla-b.ts", "const n = signal(0)")
        self.assertEqual(v.estados_sin_resolver(self.raiz), [])

    def test_invalido_pantalla_que_pide_datos_sin_resolver_estados(self):
        _pantalla(self.raiz, "rutas/a/pantalla-muda.ts", "const r = httpResource(() => '/x')\ntemplate: `@for (f of r.value()) {}`")
        _pantalla(self.raiz, "rutas/a/pantalla-rx.ts", "const r = rxResource({ stream: () => of(1) })")
        self.assertEqual(v.estados_sin_resolver(self.raiz), ["rutas/a/pantalla-muda.ts", "rutas/a/pantalla-rx.ts"])

    def test_invalido_cae_aunque_el_texto_diga_otra_cosa_en_un_comentario_de_lista_blanca_inexistente(self):
        _pantalla(self.raiz, "rutas/a/pantalla-c.ts", "// resuelve bien\nconst r = resource({})")
        self.assertEqual(v.estados_sin_resolver(self.raiz), ["rutas/a/pantalla-c.ts"])


if __name__ == "__main__":
    unittest.main()
