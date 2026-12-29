#!/usr/bin/env python3
"""Las reglas de `registrar_esquemas.py` sobre los esquemas escritos a mano.

    python3 -I scripts/test_registrar_esquemas.py
"""
import pathlib
import sys
import tempfile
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


class CargaLiteral(unittest.TestCase):
    def test_of_entries_se_lee_como_map_of(self):
        carga = 'Map.ofEntries(Map.entry("a", x.toString()), Map.entry("b", y))'
        props, motivo = re_._props(carga, {})
        self.assertEqual(motivo, "")
        self.assertEqual(props, {"a": {"type": "string"}, "b": {}})

    def test_una_entrada_no_literal_no_se_adivina(self):
        props, motivo = re_._props('Map.ofEntries(Map.entry("a", x), otra)', {})
        self.assertIsNone(props)
        self.assertIn("entrada no literal", motivo)

    def test_una_lista_de_ids_a_texto_es_una_lista_de_textos(self):
        props, _ = re_._props('Map.of("ids", x.stream() .map(UUID::toString) .toList())', {})
        self.assertEqual(props["ids"], {"type": "array", "items": TEXTO})


class CompletarTipos(unittest.TestCase):
    def test_vale_el_escrito_a_mano_solo_donde_el_codigo_calla(self):
        nuevo = re_.completar_tipos(esquema({"a": {}, "b": TEXTO, "c": {}}, ["a", "b", "c"]),
                                    esquema({"a": {"type": "array"}, "b": {"type": "integer"}, "vieja": TEXTO}, []))
        self.assertEqual(nuevo["properties"], {"a": {"type": "array"}, "b": TEXTO, "c": {}})

    def test_sin_esquema_previo_queda_igual(self):
        self.assertEqual(re_.completar_tipos(esquema({"a": {}}, ["a"]), None)["properties"], {"a": {}})


class SinConfirmar(unittest.TestCase):
    ahora = {"tipos_sin_confirmar": ["x.y.a"], "a_mano_sin_comparar": ["x.z"]}
    declarado = {**ahora, "tope_tipos_sin_confirmar": 1, "tope_a_mano_sin_comparar": 1}

    def test_ve_el_tipo_que_el_codigo_dejo_de_decir(self):
        previo = esquema({"a": TEXTO, "b": TEXTO, "c": {}}, [])
        self.assertEqual(re_.sin_confirmar("x.y", {"a": {}, "b": TEXTO, "c": {}, "nuevo": {}}, previo), ["x.y.a"])

    def test_lo_declarado_no_es_falla(self):
        self.assertEqual(re_.comparar_sin_confirmar(self.ahora, self.declarado), [])

    def test_uno_nuevo_es_falla_aunque_se_lo_declare(self):
        dos = {**self.ahora, "tipos_sin_confirmar": ["x.y.a", "x.y.b"]}
        self.assertEqual(len(re_.comparar_sin_confirmar(dos, self.declarado)), 1)
        self.assertIn("solo baja", re_.comparar_sin_confirmar(dos, {**self.declarado, **dos})[0])

    def test_un_esquema_a_mano_sin_comparar_nuevo_es_falla(self):
        dos = {**self.ahora, "a_mano_sin_comparar": ["x.z", "x.w"]}
        self.assertEqual(len(re_.comparar_sin_confirmar(dos, self.declarado)), 1)

    def test_bajar_saca_y_baja_el_tope_pero_nunca_agrega(self):
        otro = {"tipos_sin_confirmar": ["x.y.b"], "a_mano_sin_comparar": ["x.z"]}
        nuevo = re_.bajar_sin_confirmar(otro, self.declarado)
        self.assertEqual((nuevo["tipos_sin_confirmar"], nuevo["tope_tipos_sin_confirmar"]), ([], 0))
        self.assertEqual(nuevo["a_mano_sin_comparar"], ["x.z"])


REEMITE = """final class Avisos {
    static EventoDominio original(Caso c) {
        return new EventoDominio("garantia.aviso", "caso", c.id(), Map.of("id", c.id().toString()), traza());
    }

    static EventoDominio otroOriginal(Caso c) {
        return new EventoDominio("garantia.otro_aviso", "caso", c.id(), Map.of("caso", c.id().toString()), traza());
    }

    static EventoDominio deNuevo(EventoDominio e, String cuando) {
        Map<String, Object> carga = new HashMap<>(e.carga());
        carga.put("cuando", cuando.toString());
        return new EventoDominio(e.tipo(), e.agregado(), e.agregadoId(), carga, e.correlationId());
    }
}
"""
QUIEN_REEMITE = """class Avisador {
    void avisar(Caso c) {
        Pendiente p = pendiente(c);
        outbox.emitir(dsl, Avisos.deNuevo(p.evento(), "hoy"));
    }

    private record Pendiente(String marca, EventoDominio evento) {}

    private Pendiente pendiente(Caso c) {
        if (c.abierto()) {
            return new Pendiente("a", Avisos.original(c));
        }
        return new Pendiente("b", Avisos.otroOriginal(c));
    }
}
"""
EMITE = """class Efectos {
    void emitir(DSLContext dsl, String tipo, UUID id, UUID quien, Contexto ctx) {
        outbox.emitir(dsl, new EventoDominio(tipo, "medida", id, Map.of("usuarioId", quien.toString()), traza()));
    }

    void firme(DSLContext dsl, UUID id, UUID quien, Contexto ctx) {
        emitir(dsl, "identidad.medida_firme", id, quien, ctx);
        Restringidas.emitir(outbox, dsl, quien, estado, ctx);
    }
}
"""
RESTRINGIDAS = """final class Restringidas {
    static void emitir(Outbox outbox, DSLContext dsl, UUID quien, String estado, Contexto ctx) {
        outbox.emitir(dsl, new EventoDominio("identidad.restringida", "cuenta", quien, Map.of("estado", estado), traza()));
    }
}
"""


class LecturaDeAvisos(unittest.TestCase):
    """Correcto, limite e invalido (regla 65) sobre un servicio inventado: lo que no se lee sale como DESCARTE."""

    def leer(self, **clases: str) -> tuple[list[dict], list[dict]]:
        with tempfile.TemporaryDirectory(dir=re_.SERVICIOS.parent) as d:
            fuentes = []
            for clase, texto in clases.items():
                archivo = pathlib.Path(d) / "x" / f"{clase}.java"
                archivo.parent.mkdir(exist_ok=True)
                archivo.write_text(texto, encoding="utf-8")
                fuente = re_._Fuente(archivo)
                fuente.servicio = "inventado"
                fuentes.append(fuente)
            return re_.sitios(fuentes)[:2]

    def reemitido(self, resueltos: list[dict]) -> dict:
        (sitio,) = [s for s in resueltos if s["via"] == "reemision"]
        return {tipo: [props and set(props) for props, _ in lecturas] for tipo, lecturas in sitio["cargas"].items()}

    def test_reemitir_da_cada_tipo_posible_con_sus_claves_y_las_agregadas(self):
        resueltos, descartes = self.leer(Avisos=REEMITE, Avisador=QUIEN_REEMITE)
        self.assertEqual(descartes, [])
        self.assertEqual(self.reemitido(resueltos), {"garantia.aviso": [{"id", "cuando"}], "garantia.otro_aviso": [{"caso", "cuando"}]})

    def test_reemitir_algo_que_no_se_sabe_de_donde_viene_es_descarte(self):
        quien = QUIEN_REEMITE.replace("Avisos.otroOriginal(c)", "guardados.ultimo(c)")
        _, descartes = self.leer(Avisos=REEMITE, Avisador=quien)
        self.assertEqual(len(descartes), 1)
        self.assertIn("procedencia del evento no legible", descartes[0]["motivo"])

    def test_reemitir_sin_que_nadie_lo_llame_es_descarte(self):
        self.assertEqual(len(self.leer(Avisos=REEMITE)[1]), 1)

    def test_una_clave_agregada_con_condicion_no_se_da_por_leida(self):
        texto = REEMITE.replace('carga.put("cuando", cuando.toString());', 'if (x) { carga.put("cuando", "a"); }')
        resueltos, _ = self.leer(Avisos=texto, Avisador=QUIEN_REEMITE)
        self.assertEqual(self.reemitido(resueltos), {"garantia.aviso": [None], "garantia.otro_aviso": [None]})

    def test_una_carga_que_se_cambia_de_otra_forma_no_se_da_por_leida(self):
        texto = REEMITE.replace('carga.put("cuando", cuando.toString());', 'carga.remove("id");')
        resueltos, _ = self.leer(Avisos=texto, Avisador=QUIEN_REEMITE)
        self.assertEqual(self.reemitido(resueltos)["garantia.aviso"], [None])

    def test_el_metodo_del_mismo_nombre_de_otra_clase_no_es_una_llamada_al_nuestro(self):
        resueltos, descartes = self.leer(Efectos=EMITE, Restringidas=RESTRINGIDAS)
        self.assertEqual(descartes, [])
        self.assertEqual({t for s in resueltos for t, _ in s["tipos"]}, {"identidad.medida_firme", "identidad.restringida"})

    def test_si_la_otra_clase_no_declara_ese_metodo_sigue_siendo_descarte(self):
        self.assertEqual(len(self.leer(Efectos=EMITE, Restringidas="final class Restringidas extends Efectos {}")[1]), 1)


class EnElRepositorio(unittest.TestCase):
    def test_un_evento_vivo_no_pierde_su_esquema(self):
        """Los de dinero que arman la carga en otra clase: regenerar los borraba."""
        esquemas = re_.extraer()[0]
        for tipo in ("entregas.desembolso_acreditado", "nucleo_financiero.retencion_liberada", "nucleo_financiero.retencion_ejecutada"):
            self.assertIn(tipo, esquemas)

    def test_los_avisos_de_garantia_y_de_la_cuenta_se_leen_y_conservan_su_esquema(self):
        esquemas, _, descartes, _ = re_.extraer()
        self.assertEqual(descartes, [])
        for tipo in ("garantia.apelacion_resuelta", "garantia.descargo_resuelto", "identidad.medida_cuenta_firme"):
            self.assertIn(tipo, esquemas)
        self.assertIn("accesoDesde", esquemas["garantia.descargo_resuelto"]["properties"])


if __name__ == "__main__":
    unittest.main()
