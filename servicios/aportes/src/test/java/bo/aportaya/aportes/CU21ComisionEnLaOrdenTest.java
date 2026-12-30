package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela.Resultado;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * La orden de cobro de una cuota no lleva comision (2026-12-30); una emitida antes con comision se cobra como la vio la
 * persona: a la obligacion va solo la cuota y la comision sale aparte. Contra PostgreSQL real; importes sinteticos.
 */
class CU21ComisionEnLaOrdenTest extends BaseDeComisionEnLaOrden {

    @Test
    @DisplayName("cuadre · correcto: la orden nueva es la cuota, con comision cero y sin cotizacion")
    void laOrdenEsLaCuota() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        Orden o = emitir(entrada(ob.id(), prov, pagador, "500.00", "ref-c-1", "k-c-1"), pagador);

        assertThat(o.monto()).isEqualByComparingTo("500.00");
        assertThat(o.montoComision()).isEqualByComparingTo("0.00");
        assertThat(o.cotizacionComisionId()).isNull();
        assertThat(o.expiraEn().toInstant()).isEqualTo(T0.plus(VIGENCIA));

        var r = webhook("e-c-1", "ref-c-1", "500.00", T0.plusSeconds(60));
        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.evento_dominio WHERE tipo = 'aportes.comision_de_orden_cobrada' AND agregado_id = ?",
                        o.id()))
                .isZero();
    }

    @Test
    @DisplayName("reintento · límite: la misma clave dos veces es la MISMA orden y no duplica fila")
    void mismaClaveEsLaMismaOrden() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);

        Orden a = emitir(entrada(ob.id(), prov, pagador, "500.00", "ref-c-6", "k-c-6"), pagador);
        Orden b = emitir(entrada(ob.id(), prov, pagador, "500.00", "ref-c-6b", "k-c-6"), pagador);

        assertThat(b.id()).isEqualTo(a.id());
        assertThat(contar("SELECT count(*)::int FROM aportes.orden_cobro WHERE obligacion_id = ?", ob.id()))
                .isEqualTo(1);
    }

    // ---------------------------------------------------- orden emitida antes, con comision

    @Test
    @DisplayName(
            "cuadre · correcto: cobrada la orden, a la obligacion se le acredita SOLO la cuota y el aviso de comision sale aparte")
    void laComisionNoEntraAlPozo() {
        UUID pagador = fixtura.usuario();
        var ob = fixtura.obligacion(pagador, "500.00", 10);
        UUID prov = fixtura.proveedor("QR_TEST", false, 1);
        var o = ordenConComision(ob.id(), prov, pagador, "500.00", "12.50", "ref-c-3");

        var r = webhook("e-c-3", "ref-c-3", "512.50", T0.plusSeconds(60));

        assertThat(r.estado()).isEqualTo(Resultado.Estado.PROCESADO);
        assertThat(ordenes.porReferencia(dsl, "ref-c-3").orElseThrow().estado()).isEqualTo("PAGADA");
        // El pago y el aviso al pozo son por 500.00, no por 512.50.
        assertThat(dslFixtura
                        .fetchOne("SELECT monto FROM aportes.pago WHERE id = ?", r.pagoId())
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("500.00");
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT payload->>'monto' FROM aportes.evento_dominio WHERE tipo = 'aportes.aporte_cobrado' AND agregado_id = ?",
                                ob.id())
                        .get(0, String.class))
                .isEqualTo("500.00");
        assertThat(dslFixtura
                        .fetchOne("SELECT monto_pagado FROM aportes.obligacion_aporte WHERE id = ?", ob.id())
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("500.00");
        // La comision viaja APARTE, con su cotizacion, su pago y su moneda, en la misma transaccion del cobro.
        var aviso = dslFixtura.fetchOne(
                """
                SELECT payload->>'monto', payload->>'moneda', payload->>'pagoId', payload->>'cotizacionId',
                       payload->>'ordenId', payload->>'usuarioId', payload->>'grupoId', payload->>'obligacionId'
                  FROM aportes.evento_dominio WHERE tipo = 'aportes.comision_de_orden_cobrada' AND agregado_id = ?
                """,
                o.id());
        assertThat(aviso.get(0, String.class)).isEqualTo("12.50");
        assertThat(aviso.get(1, String.class)).isEqualTo("BOB");
        assertThat(aviso.get(2, String.class)).isEqualTo(r.pagoId().toString());
        assertThat(aviso.get(3, String.class))
                .isEqualTo(o.cotizacionComisionId().toString());
        assertThat(aviso.get(4, String.class)).isEqualTo(o.id().toString());
        assertThat(aviso.get(5, String.class)).isEqualTo(pagador.toString());
        assertThat(aviso.get(6, String.class)).isEqualTo(ob.grupoId().toString());
        assertThat(aviso.get(7, String.class)).isEqualTo(ob.id().toString());
    }
}
