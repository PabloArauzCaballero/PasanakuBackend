package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.SalidaCotizacion;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada.OrdenCobrada;
import bo.aportaya.tarifas.aplicacion.DevengarComisionDeOrdenCobrada.Resultado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** H3.S8.M3 · el devengo de la comision: bordes de importe, evento no fiable y sin exenciones (segunda parte). */
class CU31ComisionDeOrdenCobradaBordesTest extends BaseDeComisionDeOrdenCobrada {

    @Test
    @DisplayName(
            "cuadre · límite: una cuota chica (0.10) y una grande (9999999.99) dan comision y asiento exactos y cuadrados, sin perder un centavo")
    void bordesDeImporte() {
        for (String cuota : List.of("0.10", "9999999.99")) {
            Caso c = caso();
            SalidaCotizacion cot = cotizarComoAportes(c, cuota, "orden-comision:k-4-" + cuota);
            assertThat(cot.montoComision().mas(cot.montoImpuesto())).isEqualByComparingTo(cot.montoTotal());
            if (cuota.equals("0.10")) {
                // 2,50 % de 0.10 = 0.0025: al centavo (redondeo BANCARIO de la politica) la comision es 0.00 y NO hay
                // nada que cobrar ni asentar: aportes no emite linea de comision (monto_comision = 0).
                assertThat(cot.montoTotal().esCero()).isTrue();
                continue;
            }
            assertThat(procesar(cobrada(
                            c,
                            cot,
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            OffsetDateTime.now().minusSeconds(1))))
                    .isEqualTo(Resultado.DEVENGADA);
            BigDecimal debe = dsl.fetchOne(
                            """
                            SELECT sum((p->>'debe')::numeric) FROM tarifas.evento_dominio e, jsonb_array_elements(e.payload #> '{asiento,partidas}') p
                             WHERE e.tipo = 'tarifas.comision_devengada'
                               AND e.agregado_id = (SELECT id FROM tarifas.devengo_comision WHERE cotizacion_id = ?)
                            """,
                            cot.cotizacionId())
                    .get(0, BigDecimal.class);
            BigDecimal haber = dsl.fetchOne(
                            """
                            SELECT sum((p->>'haber')::numeric) FROM tarifas.evento_dominio e, jsonb_array_elements(e.payload #> '{asiento,partidas}') p
                             WHERE e.tipo = 'tarifas.comision_devengada'
                               AND e.agregado_id = (SELECT id FROM tarifas.devengo_comision WHERE cotizacion_id = ?)
                            """,
                            cot.cotizacionId())
                    .get(0, BigDecimal.class);
            assertThat(debe)
                    .as("cuota %s", cuota)
                    .isEqualByComparingTo(haber)
                    .isEqualByComparingTo(cot.montoTotal().monto());
        }
    }

    // ----------------------------------------------------------------- invalido

    @Test
    @DisplayName(
            "rechaza · inválido: un importe distinto del de la cotizacion, en otra moneda o una cotizacion que no existe se RECHAZA y no deja NADA (ni devengo, ni cargo, ni evento consumido)")
    void elEventoNoSeFia() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-5");
        OffsetDateTime cuando = OffsetDateTime.now().minusSeconds(5);
        UUID eventoDeMas = UUID.randomUUID();
        var deMas = new OrdenCobrada(
                eventoDeMas,
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.usuario(),
                cot.cotizacionId(),
                cot.montoTotal().mas(bob("0.01")),
                cuando);
        var otraMoneda = new OrdenCobrada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.usuario(),
                cot.cotizacionId(),
                Dinero.de(cot.montoTotal().monto(), Moneda.USD),
                cuando);
        var sinCotizacion = new OrdenCobrada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                c.grupo(),
                c.usuario(),
                UUID.randomUUID(),
                cot.montoTotal(),
                cuando);

        assertThatThrownBy(() -> procesar(deMas))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no es el de la cotizacion");
        assertThatThrownBy(() -> procesar(otraMoneda)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> procesar(sinCotizacion))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no existe");

        assertThat(devengosDe(cot.cotizacionId())).isZero();
        // El rechazo NO marca el evento como consumido: al corregirse la causa se puede reprocesar.
        assertThat(contar("SELECT count(*)::int FROM tarifas.evento_consumido WHERE id_evento = ?", eventoDeMas))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza · inválido (D21): no hay estado EXONERADO ni tabla de exenciones, y CU-31 sigue rechazando descuento y exencion total antes de escribir")
    void sinDescuentosNiExenciones() {
        Caso c = caso();
        SalidaCotizacion cot = cotizarComoAportes(c, "500.00", "orden-comision:k-6");

        assertThat(dsl.fetchOne("SELECT to_regclass('tarifas.exencion_comision')::text")
                        .get(0))
                .isNull();
        String insertarExonerado =
                """
                INSERT INTO tarifas.devengo_comision
                    (id, concepto_tarifa_id, tarifario_id, usuario_obligado_id, referencia_tipo, referencia_id, monto_base,
                     monto_comision, monto_descuento, monto_impuesto, monto_total, moneda, estado, fecha_devengo,
                     periodo_contable, clave_idempotencia)
                SELECT gen_random_uuid(), concepto_tarifa_id, tarifario_id, '%s', 'PAGO', gen_random_uuid(), 100, 1, 0, 0, 1,
                       'BOB', 'EXONERADO', now(), '2026-12', 'exonerado-' || gen_random_uuid()
                  FROM tarifas.cotizacion_comision WHERE id = '%s'
                """
                        .formatted(c.usuario(), cot.cotizacionId());
        assertThat(rechazaLaBase(insertarExonerado)).contains("ck_devengo_comision_estado");

        for (boolean exento : new boolean[] {true, false}) {
            var entrada = new bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaDevengo(
                    "d21-" + exento,
                    cot.cotizacionId(),
                    UUID.randomUUID(),
                    "PAGO",
                    UUID.randomUUID(),
                    c.usuario(),
                    Optional.empty(),
                    exento ? bob("0.00") : bob("1.00"),
                    exento);
            assertThatThrownBy(() -> transaccion.execute(t -> devengoCU.devengar(entrada, c.ctx())))
                    .isInstanceOf(ErrorDeNegocio.class)
                    .hasMessageContaining("no admite descuentos ni exenciones");
        }
        assertThat(devengosDe(cot.cotizacionId())).isZero();
    }
}
