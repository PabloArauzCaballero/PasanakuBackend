package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H8.S1.M4 · El mayor registra el desembolso que el proveedor CONFIRMO: {@code entregas.desembolso_acreditado} trae el
 * asiento propuesto (POZO_GRUPO al debe, DESEMBOLSO_CONFIRMADO al haber, por el principal COMPLETO) y nucleo-financiero
 * lo asienta UNA vez. El productor (entregas) es un doble de CONTRATO: el evento se arma con la forma exacta de
 * {@code AsientoDeEntrega.comoCarga}. El recorrido contra entregas y Kafka reales vive en
 * {@code despliegue/ensayos/integracion}.
 */
class CU24EntregasEventosTest extends BaseDeEventosDeAsientos {

    @BeforeAll
    static void mapeoDelDesembolso() {
        for (String moneda : java.util.List.of("BOB", "USD")) {
            String codigo =
                    "L.DES." + moneda + "." + UUID.randomUUID().toString().substring(0, 6);
            fixtura.cuentaDeMovimiento(codigo, "ACTIVO", "DEUDORA", moneda);
            MAPEO.put("DESEMBOLSO_CONFIRMADO." + moneda, codigo);
        }
    }

    @Test
    @DisplayName(
            "evento duplicado: el desembolso acreditado de una entrega, entregado dos veces, se asienta UNA vez y cuadra por el principal completo")
    void elDesembolsoSeAsientaUnaVez() {
        UUID entrega = UUID.randomUUID();
        var e = evento(
                UUID.randomUUID(),
                "entregas.desembolso_acreditado",
                carga("ENTREGA", entrega, "POZO_GRUPO", "DESEMBOLSO_CONFIRMADO", "6000.00", "BOB"));

        var primera = procesar(e);
        var segunda = procesar(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(asientos(entrega)).isEqualTo(1);
        assertThat(marcas(e.eventoId())).isEqualTo(1);
        var sumas = dsl.fetchOne(
                "SELECT SUM(debe), SUM(haber), count(*) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                primera.asientoId().orElseThrow());
        assertThat(sumas.get(0).toString())
                .isEqualTo("6000.00")
                .isEqualTo(sumas.get(1).toString());
        assertThat(((Number) sumas.get(2)).intValue()).isEqualTo(2);
        System.out.println("ASIENTO | evento desembolso_acreditado | debe=" + sumas.get(0) + " haber=" + sumas.get(1)
                + " | consumido 2 veces -> asientos=" + asientos(entrega));
    }

    @Test
    @DisplayName(
            "cuadre: con deducciones (H1.S2.M3): D pozo 1000 = H desembolso 900 + H deduccion 100, una vez; y sin mapeo de la deduccion no se asienta (AP-CU24-02)")
    void conDeducciones() {
        for (String moneda : java.util.List.of("BOB")) {
            String codigo =
                    "L.DED." + moneda + "." + UUID.randomUUID().toString().substring(0, 6);
            fixtura.cuentaDeMovimiento(codigo, "INGRESO", "ACREEDORA", moneda);
            MAPEO.put("DEDUCCION_COMISION_PLATAFORMA." + moneda, codigo);
        }
        UUID entrega = UUID.randomUUID();
        var asiento = JSON.createObjectNode().put("origenTipo", "ENTREGA").put("origenId", entrega.toString());
        var ps = asiento.putArray("partidas");
        ps.addObject()
                .put("cuenta", "POZO_GRUPO")
                .put("debe", "1000.00")
                .put("haber", "0.00")
                .put("moneda", "BOB");
        ps.addObject()
                .put("cuenta", "DESEMBOLSO_CONFIRMADO")
                .put("debe", "0.00")
                .put("haber", "900.00")
                .put("moneda", "BOB");
        ps.addObject()
                .put("cuenta", "DEDUCCION_COMISION_PLATAFORMA")
                .put("debe", "0.00")
                .put("haber", "100.00")
                .put("moneda", "BOB");
        var e = evento(
                UUID.randomUUID(),
                "entregas.desembolso_acreditado",
                JSON.createObjectNode().set("asiento", asiento));

        var primera = procesar(e);
        var segunda = procesar(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(asientos(entrega)).isEqualTo(1);
        var f = dsl.fetchOne(
                "SELECT SUM(debe), SUM(haber), count(*) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                primera.asientoId().orElseThrow());
        assertThat(f.get(0).toString()).isEqualTo("1000.00").isEqualTo(f.get(1).toString());
        assertThat(((Number) f.get(2)).intValue()).isEqualTo(3);

        // Otra entrega, con un tipo de deduccion que contabilidad NO mapeo: no se asienta ni se marca.
        UUID otra = UUID.randomUUID();
        var sinMapeo = JSON.createObjectNode().put("origenTipo", "ENTREGA").put("origenId", otra.toString());
        var qs = sinMapeo.putArray("partidas");
        qs.addObject()
                .put("cuenta", "POZO_GRUPO")
                .put("debe", "50.00")
                .put("haber", "0.00")
                .put("moneda", "BOB");
        qs.addObject()
                .put("cuenta", "DESEMBOLSO_CONFIRMADO")
                .put("debe", "0.00")
                .put("haber", "40.00")
                .put("moneda", "BOB");
        qs.addObject()
                .put("cuenta", "DEDUCCION_RETENCION_IMPUESTO")
                .put("debe", "0.00")
                .put("haber", "10.00")
                .put("moneda", "BOB");
        var rechazado = evento(
                UUID.randomUUID(),
                "entregas.desembolso_acreditado",
                JSON.createObjectNode().set("asiento", sinMapeo));
        assertThatThrownBy(() -> procesar(rechazado))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-02"));
        assertThat(asientos(otra)).isZero();
        assertThat(marcas(rechazado.eventoId())).isZero();
        System.out.println("ASIENTO | entrega con deduccion | debe=" + f.get(0) + " haber=" + f.get(1) + " lineas="
                + f.get(2) + " | consumido 2 veces -> asientos=" + asientos(entrega)
                + " | deduccion sin mapeo -> AP-CU24-02, asientos=" + asientos(otra));
    }

    @Test
    @DisplayName(
            "rechaza: un desembolso con una cuenta logica sin codigo en el plan (AP-CU24-02) no deja asiento ni marca de consumo")
    void sinMapeoNoSeAsienta() {
        UUID entrega = UUID.randomUUID();
        var e = evento(
                UUID.randomUUID(),
                "entregas.desembolso_acreditado",
                carga("ENTREGA", entrega, "POZO_GRUPO", "CUENTA_QUE_NO_EXISTE", "10.00", "BOB"));

        assertThatThrownBy(() -> procesar(e))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-02"));

        assertThat(asientos(entrega)).isZero();
        assertThat(marcas(e.eventoId())).isZero();
    }
}
