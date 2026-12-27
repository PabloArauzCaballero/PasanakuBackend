#!/usr/bin/env python3
"""
Pruebas del generador del catálogo de datos (la semilla que sirve `auditoria`).

    python3 -I scripts/test_catalogo_de_datos.py      (desde la raíz del repo)

No usan dobles: corren contra el modelo y el DDL reales del repo, que son lo que el catálogo tiene que describir.
"""

import pathlib
import re
import sys
import unittest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

import catalogo_de_datos as cat  # noqa: E402


class CatalogoDeDatosTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.catalogo = cat.construir()
        cls.por_nombre = {(t["esquema"], t["tabla"]): t for t in cls.catalogo["tablas"]}

    def test_esquemas_son_objetos_con_sus_cifras(self):
        detalle = {e["nombre"]: e for e in self.catalogo["detalleDeEsquemas"]}
        self.assertEqual(sorted(detalle), self.catalogo["esquemas"])
        aportes = detalle["aportes"]
        self.assertEqual(aportes["servicio"], "aportes")
        self.assertTrue(aportes["descripcion"])
        self.assertEqual(aportes["tablas"], sum(1 for t in self.catalogo["tablas"] if t["esquema"] == "aportes"))
        self.assertNotIn("servicio", detalle["catalogo"], "el esquema compartido no tiene servicio dueño")
        self.assertEqual(sum(e["tablas"] for e in detalle.values()), len(self.catalogo["tablas"]))

    def test_relaciones_coinciden_con_el_ddl(self):
        texto = "".join(f.read_text(encoding="utf-8") for f in sorted((cat.SQL / "20_claves").glob("*.sql")))
        en_ddl = {m[3]: m[8] for m in cat.FK_DDL.finditer(texto)}
        salientes = [r for t in self.catalogo["tablas"] for r in t["relaciones"]["salientes"]]
        self.assertEqual(len(salientes), len(en_ddl), "cada FK del modelo es una restricción del DDL y viceversa")
        for r in salientes:
            self.assertEqual(en_ddl[r["restriccion"]], r["alBorrar"], r["restriccion"])
            self.assertEqual(r["columnaDestino"], "id")
            self.assertIn(r["cardinalidad"], ("N:1", "1:1"))

    def test_al_borrar_sigue_la_nulabilidad(self):
        for t in self.catalogo["tablas"]:
            for r in t["relaciones"]["salientes"]:
                # La bitacora de lectura es append-only y exige un afectado (usuario o negocio): borrar al usuario se frena.
                fija = r["restriccion"] == "fk_registro_acceso_datos_usuario_afectado_id"
                self.assertEqual(r["alBorrar"], "RESTRICT" if r["obligatoria"] or fija else "SET NULL", r["restriccion"])

    def test_entrante_es_la_saliente_vista_desde_el_otro_lado(self):
        pago = self.por_nombre[("aportes", "pago")]
        entrante = next(r for r in pago["relaciones"]["entrantes"] if r["tabla"] == "constancia_pago")
        constancia = self.por_nombre[("aportes", "constancia_pago")]
        saliente = next(r for r in constancia["relaciones"]["salientes"] if r["tabla"] == "pago")
        self.assertEqual(entrante["restriccion"], saliente["restriccion"])
        self.assertEqual(entrante["cardinalidad"], saliente["cardinalidad"])

    def test_columna_unica_vuelve_la_relacion_uno_a_uno(self):
        unicas = cat.unicas_del_ddl()
        for t in self.catalogo["tablas"]:
            for r in t["relaciones"]["salientes"]:
                es_unica = (t["esquema"], t["tabla"], r["columna"]) in unicas
                self.assertEqual(r["cardinalidad"], "1:1" if es_unica else "N:1", r["restriccion"])

    def test_columna_fk_trae_el_esquema_destino(self):
        pago = self.por_nombre[("aportes", "pago")]
        obligacion = next(c for c in pago["columnas"] if c["nombre"] == "obligacion_id")
        self.assertEqual((obligacion["referencia"], obligacion["esquemaReferencia"]), ("obligacion_aporte", "aportes"))

    def test_clasificacion_por_tabla_cuenta_las_columnas_sensibles(self):
        for t in self.catalogo["tablas"]:
            esperado = sum(1 for c in t["columnas"] if c["sensibilidad"] == "FINANCIERO")
            self.assertEqual(t["clasificacion"]["financieros"], esperado)
        self.assertGreater(self.por_nombre[("aportes", "pago")]["clasificacion"]["financieros"], 0)

    def test_tablas_de_infraestructura_estan_y_se_distinguen(self):
        texto = "".join(f.read_text(encoding="utf-8") for f in cat.INFRA_ARCHIVOS)
        en_ddl = set(re.findall(r"CREATE TABLE IF NOT EXISTS (\w+)\.(\w+) \(", texto))
        infra = {(t["esquema"], t["tabla"]) for t in self.catalogo["tablas"] if t["tipo"] == "INFRAESTRUCTURA"}
        self.assertEqual(infra, en_ddl)
        outbox = self.por_nombre[("aportes", "evento_dominio")]
        self.assertTrue(outbox["negocio"]["queEs"])
        self.assertIn("tipo", [c["nombre"] for c in outbox["columnas"]])
        consumo = self.por_nombre[("aportes", "evento_consumido")]
        self.assertEqual([c["nombre"] for c in consumo["columnas"] if c["pk"]], ["id_evento", "consumidor"])

    def test_borrador_de_onboarding_catalogado_con_datos_personales(self):
        # H4.S3.M3: el borrador es expediente a medio cargar y paso de `identidad` a `kyc` (AMB-F5, AMB-F6).
        b = self.por_nombre[("kyc", "borrador_onboarding")]
        self.assertEqual(b["tipo"], "INFRAESTRUCTURA")
        self.assertEqual(b["servicio"], "kyc")
        self.assertTrue(b["negocio"]["negocio"])
        # «Qué es» sale del COMMENT ON TABLE que el generador del DDL escribe: la descripción oficial, no un encabezado.
        self.assertEqual(b["negocio"]["queEs"], "Datos de un alta a medio llenar para retomarla; se borra al completar el alta.")
        self.assertGreater(b["clasificacion"]["personales"], 0)
        columnas = {c["nombre"]: c for c in b["columnas"]}
        self.assertEqual([n for n, c in columnas.items() if c["pk"]], ["correo"])
        self.assertEqual(columnas["fecha_nacimiento"]["tipo"], "DATE")
        self.assertFalse(columnas["paso_pendiente"]["nulable"])
        self.assertTrue(columnas["nombres"]["nulable"])

    def test_operaciones_salen_de_los_casos_de_uso_y_la_matriz(self):
        pago = self.por_nombre[("aportes", "pago")]["operaciones"]
        codigos = [o["casoDeUso"] for o in pago]
        self.assertIn("CU-21", codigos)
        self.assertEqual(codigos, sorted(codigos, key=lambda c: int(c.split("-")[1])))
        cu21 = next(o for o in pago if o["casoDeUso"] == "CU-21")
        self.assertTrue(cu21["titulo"])
        texto = next(cat.CASOS.glob("CU-21 *.md")).read_text(encoding="utf-8")
        self.assertIn("[[pago", texto)  # la tabla figura porque el CU la enlaza, no por inferencia
        matriz = cat.MATRIZ.read_text(encoding="utf-8")
        for e in cu21["endpoints"]:
            self.assertIn(f"| {e['servicio']} | {e['metodo']} | `{e['ruta']}` | `{e['operationId']}` |", matriz)
        # Las de infraestructura no las nombra ningún caso de uso: sin operaciones.
        self.assertEqual(self.por_nombre[("aportes", "evento_dominio")]["operaciones"], [])

    def test_narrativa_conserva_parrafos_y_vinetas(self):
        ficha = cat._ficha("### `x`\n**Para qué sirve (negocio).** Resuelve problemas\nprácticos:\n\n"
                           "- Una **orden**: la primera\n  expiró.\n- `referencia` concilia.\n\nCierre.\n")
        self.assertEqual(ficha["negocio"],
                         "Resuelve problemas prácticos:\n\n- Una **orden**: la primera expiró.\n- `referencia` concilia.\n\nCierre.")
        self.assertEqual(cat._narrativa("Regla dura.\n\n---\n"), "Regla dura.")
        self.assertFalse(any(v.rstrip().endswith("---") for t in self.catalogo["tablas"]
                             for v in [*t["negocio"].values(), t.get("notaDeSistema")] if v))
        real = self.por_nombre[("aportes", "orden_cobro")]["negocio"]["negocio"]
        self.assertIn("prácticos:\n\n- Una obligación puede tener **varias órdenes**", real)
        self.assertIn("\n- `permiteMontoAbierto` cubre el pago parcial", real)

    def test_parrafo_que_abre_con_columna_se_une_al_anterior(self):
        self.assertEqual(cat._sin_nulos("Cada paso cuenta.\n\n`clicks` mide la conversión."),
                         "Cada paso cuenta. clicks mide la conversión.")
        # After a bullet it stays apart: joining would glue the sentence to the last item.
        self.assertEqual(cat._sin_nulos("Formas:\n- PAGO: pagó.\n\n`origen` las distingue."),
                         "Formas:\n- PAGO: pagó.\n\norigen las distingue.")
        self.assertEqual(cat._sin_nulos("Uno.\n\nDos sin columna."), "Uno.\n\nDos sin columna.")
        # Bold-led paragraphs («**`hashAnterior` — encadenamiento.**») are subheadings and stay apart on purpose.
        textos = [cat._unir_parrafos_de_columna(v) for t in self.catalogo["tablas"]
                  for v in [*t["negocio"].values(), t.get("notaDeSistema")] if v]
        sueltos = [b[:60] for x in textos for a, b in zip(x.split("\n\n"), x.split("\n\n")[1:])
                   if b.startswith("`") and not re.match(r"(-|\d+\.)\s", a.rsplit("\n", 1)[-1])]
        self.assertEqual(sueltos, [])

    def test_vineta_con_varias_columnas_explica_a_cada_una(self):
        ficha = cat._ficha("### `X` / `x`\n- `montoA` y `montoB`: lo que se explica.\n- `esManual` + `registradoPor`: otra.\n")
        self.assertEqual(ficha["columnas"]["montoA"], "lo que se explica.")
        self.assertEqual(ficha["columnas"]["montoB"], "lo que se explica.")
        self.assertEqual(ficha["columnas"]["registradoPor"], "otra.")

    def test_orden_determinista(self):
        claves = [(t["esquema"], t["tabla"]) for t in self.catalogo["tablas"]]
        self.assertEqual(claves, sorted(claves))
        self.assertEqual(len(claves), len(set(claves)))


if __name__ == "__main__":
    unittest.main()
