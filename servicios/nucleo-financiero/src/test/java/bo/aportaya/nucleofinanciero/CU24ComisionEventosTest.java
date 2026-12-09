package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S2.M1 · El mayor registra la comision DEVENGADA: {@code tarifas.comision_devengada} trae el asiento propuesto
 * (D comisiones por cobrar / H ingreso / H impuesto) y nucleo-financiero lo asienta UNA vez. El productor (tarifas) es un
 * doble de CONTRATO: la carga tiene la forma exacta de {@code AsientoDeComision.comoCarga} (su prueba vive en tarifas).
 * Importes y cuentas sinteticos.
 */
class CU24ComisionEventosTest extends BaseDeEventosDeAsientos {

    @BeforeAll
    static void mapeoDeLaComision() {
        for (String moneda : List.of("BOB", "USD")) {
            String s = UUID.randomUUID().toString().substring(0, 6);
            map("COMISIONES_POR_COBRAR", moneda, "L.CXC." + moneda + "." + s, "ACTIVO", "DEUDORA");
            map("INGRESO_COMISIONES", moneda, "L.ING." + moneda + "." + s, "INGRESO", "ACREEDORA");
            map("IMPUESTO_POR_PAGAR", moneda, "L.IMP." + moneda + "." + s, "PASIVO", "ACREEDORA");
        }
    }

    private static void map(String logica, String moneda, String codigo, String tipo, String naturaleza) {
        fixtura.cuentaDeMovimiento(codigo, tipo, naturaleza, moneda);
        MAPEO.put(logica + "." + moneda, codigo);
    }

    private JsonNode devengo(UUID devengo, String total, String ingreso, String impuesto, String moneda) {
        var asiento = JSON.createObjectNode().put("origenTipo", "COMISION").put("origenId", devengo.toString());
        var ps = asiento.putArray("partidas");
        ps.addObject()
                .put("cuenta", "COMISIONES_POR_COBRAR")
                .put("debe", total)
                .put("haber", "0.00")
                .put("moneda", moneda);
        ps.addObject()
                .put("cuenta", "INGRESO_COMISIONES")
                .put("debe", "0.00")
                .put("haber", ingreso)
                .put("moneda", moneda);
        if (impuesto != null) {
            ps.addObject()
                    .put("cuenta", "IMPUESTO_POR_PAGAR")
                    .put("debe", "0.00")
                    .put("haber", impuesto)
                    .put("moneda", moneda);
        }
        return JSON.createObjectNode().put("moneda", moneda).set("asiento", asiento);
    }

    @Test
    @DisplayName(
            "evento duplicado: un devengo de 11.30 con impuesto 1.30 se asienta UNA vez, en 3 lineas, debe = haber")
    void elDevengoSeAsientaUnaVez() {
        UUID devengo = UUID.randomUUID();
        // D21: el evento lleva el CODIGO de cuenta de la decision (el consumidor lo verifica contra el plan).
        var e = evento(
                UUID.randomUUID(),
                "tarifas.comision_devengada",
                conCodigos(devengo("11.30", devengo, "10.00", "1.30")));

        var primera = procesar(e);
        var segunda = procesar(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(asientos(devengo)).isEqualTo(1);
        var f = dsl.fetchOne(
                "SELECT SUM(debe), SUM(haber), count(*) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                primera.asientoId().orElseThrow());
        assertThat(f.get(0).toString()).isEqualTo("11.30").isEqualTo(f.get(1).toString());
        assertThat(((Number) f.get(2)).intValue()).isEqualTo(3);
        var origen = dsl.fetchOne(
                "SELECT origen_tipo FROM nucleo_financiero.asiento_contable WHERE id = ?",
                primera.asientoId().orElseThrow());
        assertThat(origen.get(0)).isEqualTo("COMISION");
        System.out.println("ASIENTO | tarifas.comision_devengada | debe=" + f.get(0) + " haber=" + f.get(1) + " lineas="
                + f.get(2) + " | consumido 2 veces -> asientos=" + asientos(devengo));
    }

    @Test
    @DisplayName(
            "cuadre: limite, sin impuesto el asiento es de 2 lineas; un devengo exonerado (partidas vacias) no asienta nada")
    void bordes() {
        UUID sinImpuesto = UUID.randomUUID();
        var r = procesar(evento(
                UUID.randomUUID(), "tarifas.comision_devengada", devengo(sinImpuesto, "10.00", "10.00", null, "BOB")));
        assertThat(r.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(((Number) dsl.fetchOne(
                                        "SELECT count(*) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                                        r.asientoId().orElseThrow())
                                .get(0))
                        .intValue())
                .isEqualTo(2);

        UUID exonerado = UUID.randomUUID();
        var vacio = JSON.createObjectNode().put("moneda", "BOB");
        vacio.putObject("asiento")
                .put("origenTipo", "COMISION")
                .put("origenId", exonerado.toString())
                .putArray("partidas");
        var ev = evento(UUID.randomUUID(), "tarifas.comision_devengada", vacio);
        assertThat(procesar(ev).resultado()).isEqualTo(Resultado.SIN_ASIENTO);
        assertThat(asientos(exonerado)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza: sin cuenta del plan para la moneda (AP-CU24-02) o con partidas que no cuadran (rechazo) no deja asiento ni marca")
    void invalidos() {
        UUID sinMapeo = UUID.randomUUID();
        var e = evento(
                UUID.randomUUID(), "tarifas.comision_devengada", devengo(sinMapeo, "11.30", "10.00", "1.30", "BOB"));
        String guardado = MAPEO.remove("IMPUESTO_POR_PAGAR.BOB");
        try {
            assertThatThrownBy(() -> procesar(e))
                    .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-02"));
        } finally {
            MAPEO.put("IMPUESTO_POR_PAGAR.BOB", guardado);
        }
        assertThat(asientos(sinMapeo)).isZero();
        assertThat(marcas(e.eventoId())).isZero();

        UUID descuadrado = UUID.randomUUID();
        var d = evento(
                UUID.randomUUID(), "tarifas.comision_devengada", devengo(descuadrado, "11.30", "10.00", "1.00", "BOB"));
        assertThatThrownBy(() -> procesar(d));
        assertThat(asientos(descuadrado)).isZero();
        assertThat(marcas(d.eventoId())).isZero();

        // D21: un codigo que el plan no tiene rechaza el evento entero (AP-CU24-02), con su cuenta logica mapeada o no.
        UUID codigoInexistente = UUID.randomUUID();
        var carga = conCodigos(devengo("11.30", codigoInexistente, "10.00", "1.30"));
        ((com.fasterxml.jackson.databind.node.ObjectNode)
                        carga.path("asiento").path("partidas").get(0))
                .put("cuentaCodigo", "9.9.99");
        var c = evento(UUID.randomUUID(), "tarifas.comision_devengada", carga);
        assertThatThrownBy(() -> procesar(c))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-02"));
        assertThat(asientos(codigoInexistente)).isZero();
        assertThat(marcas(c.eventoId())).isZero();
    }

    /** Lo que hace tarifas desde D21: cada partida con el codigo del plan de su cuenta (aca, el de la fixtura). */
    private static JsonNode conCodigos(JsonNode carga) {
        for (JsonNode p : carga.path("asiento").path("partidas")) {
            ((com.fasterxml.jackson.databind.node.ObjectNode) p)
                    .put(
                            "cuentaCodigo",
                            MAPEO.get(p.path("cuenta").asText() + "."
                                    + p.path("moneda").asText()));
        }
        return carga;
    }

    private JsonNode devengo(String total, UUID devengo, String ingreso, String impuesto) {
        return devengo(devengo, total, ingreso, impuesto, "BOB");
    }
}
