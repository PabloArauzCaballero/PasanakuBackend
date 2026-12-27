package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.SalidaCotizacion;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada.Resultado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 (D21) · la comision de Pasanaku que viajo en el QR de un aporte, DEVENGADA Y ASENTADA APARTE, contra PostgreSQL
 * real y el CU-30/CU-31 REALES (no dobles): lo que `aportes` pide a `tarifas` (cotizar la cuota) y lo que `tarifas` hace
 * cuando `aportes` avisa que el QR se pago ({@code aportes.comision_de_orden_cobrada}). El productor del aviso es un doble
 * declarado: aca se arma el evento a mano con el contenido del pacto. Tres niveles (regla 65): correcto, limite e invalido.
 *
 * <p>Regla 91: decimales exactos, un solo efecto por orden (idempotencia), el asiento propuesto CUADRA (debe = haber), el
 * importe del evento no se fia (se compara con el de la cotizacion) y no existen descuento ni exencion (D21).
 */
class CU31ComisionDeOrdenCobradaTest extends BaseDeComisionDeOrdenCobrada {

    @Test
    @DisplayName(
            "cuadre · correcto: el cobro del QR devenga la comision contra la cotizacion vista, anota el cobro y propone el asiento que CUADRA")
    void devengaYAsientaAparte() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-1");
        // 2,50 % de 500.00 = 12.50 exactos; el IVA se suma encima y la suma es exacta.
        assertThat(cot.montoComision()).isEqualByComparingTo(bob("12.50"));
        assertThat(cot.montoComision().mas(cot.montoImpuesto())).isEqualByComparingTo(cot.montoTotal());
        UUID orden = UUID.randomUUID();
        var evento =
                cobrada(c, cot, UUID.randomUUID(), orden, OffsetDateTime.now().minusSeconds(5));

        assertThat(procesar(evento)).isEqualTo(Resultado.DEVENGADA);

        var devengo = dslFixtura.fetchOne(
                """
                SELECT id, estado, monto_base, monto_comision, monto_descuento, monto_impuesto, monto_total, moneda,
                       referencia_tipo, referencia_id, usuario_obligado_id, grupo_id, clave_idempotencia
                  FROM tarifas.devengo_comision WHERE cotizacion_id = ?
                """,
                cot.cotizacionId());
        assertThat(devengo.get("estado")).isEqualTo("DEVENGADO");
        assertThat(devengo.get("monto_base", BigDecimal.class)).isEqualByComparingTo("500.00");
        assertThat(devengo.get("monto_comision", BigDecimal.class)).isEqualByComparingTo("12.50");
        assertThat(devengo.get("monto_descuento", BigDecimal.class)).isEqualByComparingTo("0.00");
        assertThat(devengo.get("monto_total", BigDecimal.class))
                .isEqualByComparingTo(cot.montoTotal().monto());
        assertThat(devengo.get("moneda")).isEqualTo("BOB");
        assertThat(devengo.get("referencia_tipo")).isEqualTo("PAGO");
        assertThat(devengo.get("referencia_id", UUID.class)).isEqualTo(evento.pagoId());
        assertThat(devengo.get("usuario_obligado_id", UUID.class)).isEqualTo(c.usuario());
        assertThat(devengo.get("clave_idempotencia")).isEqualTo("orden:" + orden + ":comision");
        // El cobro ya entro con el QR: un cargo COBRADO por el total, via OBLIGACION_DE_APORTE.
        var cargo = dslFixtura.fetchOne(
                "SELECT forma_cobro, estado, monto_cobrado FROM tarifas.cargo_comision WHERE devengo_id = ?",
                devengo.get("id", UUID.class));
        assertThat(cargo.get("forma_cobro")).isEqualTo("OBLIGACION_DE_APORTE");
        assertThat(cargo.get("estado")).isEqualTo("COBRADO");
        assertThat(cargo.get("monto_cobrado", BigDecimal.class))
                .isEqualByComparingTo(cot.montoTotal().monto());

        // El asiento propuesto (lo registra nucleo-financiero una sola vez): D por cobrar = H ingreso + H impuesto.
        var partidas = dslFixtura.fetch(
                """
                SELECT p->>'cuenta' AS cuenta, p->>'cuentaCodigo' AS codigo, (p->>'debe')::numeric AS debe, (p->>'haber')::numeric AS haber
                  FROM tarifas.evento_dominio e, jsonb_array_elements(e.payload #> '{asiento,partidas}') p
                 WHERE e.agregado_id = ? AND e.tipo = 'tarifas.comision_devengada'
                 ORDER BY p->>'cuenta'
                """,
                devengo.get("id", UUID.class));
        assertThat(partidas).hasSize(3);
        // Evidencia (regla 91.6.1): el asiento propuesto, partida por partida, con su suma.
        partidas.forEach(r -> System.out.println("EVIDENCIA asiento comision · cuenta=" + r.get("cuenta") + " codigo="
                + r.get("codigo") + " debe=" + r.get("debe") + " haber=" + r.get("haber")));
        BigDecimal debe =
                partidas.stream().map(r -> r.get("debe", BigDecimal.class)).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal haber =
                partidas.stream().map(r -> r.get("haber", BigDecimal.class)).reduce(BigDecimal.ZERO, BigDecimal::add);
        System.out.println("EVIDENCIA asiento comision · SUMA debe=" + debe + " haber=" + haber + " cotizacion.total="
                + cot.montoTotal());
        assertThat(debe).isEqualByComparingTo(cot.montoTotal().monto()).isEqualByComparingTo(haber);
        assertThat(partidas.stream().map(r -> r.get("codigo", String.class)).toList())
                .containsExactlyInAnyOrder("1.2.01", "4.1.01", "2.2.01");
        // Una sola vez cada aviso.
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.evento_dominio WHERE agregado_id = ? AND tipo = 'tarifas.comision_devengada'",
                        devengo.get("id", UUID.class)))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.evento_dominio WHERE agregado_id = ? AND tipo = 'tarifas.comision_cobrada'",
                        devengo.get("id", UUID.class)))
                .isEqualTo(1);
    }

    // ------------------------------------------------------------------ limite

    @Test
    @DisplayName(
            "reintento · límite (idempotencia): el MISMO evento dos veces es DUPLICADO; OTRO evento sobre la misma orden es YA_DEVENGADA: un devengo, un cargo, un asiento")
    void unSoloEfectoPorOrden() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-2");
        UUID orden = UUID.randomUUID();
        UUID eventoId = UUID.randomUUID();
        OffsetDateTime cuando = OffsetDateTime.now().minusSeconds(5);

        assertThat(procesar(cobrada(c, cot, eventoId, orden, cuando))).isEqualTo(Resultado.DEVENGADA);
        assertThat(procesar(cobrada(c, cot, eventoId, orden, cuando))).isEqualTo(Resultado.DUPLICADO);
        assertThat(procesar(cobrada(c, cot, UUID.randomUUID(), orden, cuando))).isEqualTo(Resultado.YA_DEVENGADA);

        assertThat(devengosDe(cot.cotizacionId())).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.cargo_comision c JOIN tarifas.devengo_comision d ON d.id = c.devengo_id WHERE d.cotizacion_id = ?",
                        cot.cotizacionId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.evento_dominio e JOIN tarifas.devengo_comision d ON d.id = e.agregado_id WHERE d.cotizacion_id = ? AND e.tipo = 'tarifas.comision_devengada'",
                        cot.cotizacionId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre · límite: el evento llega TARDE (la cotizacion ya vencio) pero el pago fue dentro de su vigencia: se devenga; en el instante exacto del vencimiento, no")
    void valeLaVigenciaAlMomentoDelPago() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-3");
        // La cotizacion vencio hace una hora (el evento tardo en llegar): se fija su vigencia en el pasado.
        OffsetDateTime vence = OffsetDateTime.now().minusHours(1).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        dslFixtura.execute(
                "UPDATE tarifas.cotizacion_comision SET valida_hasta = CAST(? AS timestamptz) WHERE id = ?",
                vence.toString(),
                cot.cotizacionId());

        // En el instante exacto en que vence ya no vale (VigenciaDeCotizacion): se rechaza y no queda nada.
        assertThatThrownBy(() -> procesar(cobrada(c, cot, UUID.randomUUID(), UUID.randomUUID(), vence)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("vencio");
        assertThat(devengosDe(cot.cotizacionId())).isZero();
        // Un milisegundo antes se pago con el precio vigente: se devenga aunque el evento llegue una hora despues.
        assertThat(procesar(cobrada(c, cot, UUID.randomUUID(), UUID.randomUUID(), vence.minusNanos(1_000_000))))
                .isEqualTo(Resultado.DEVENGADA);
        assertThat(devengosDe(cot.cotizacionId())).isEqualTo(1);
        // El periodo contable es el del hecho (cuando se pago), no el de hoy.
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT periodo_contable FROM tarifas.devengo_comision WHERE cotizacion_id = ?",
                                cot.cotizacionId())
                        .get(0, String.class))
                .isEqualTo(String.format("%04d-%02d", vence.getYear(), vence.getMonthValue()));
    }
}
