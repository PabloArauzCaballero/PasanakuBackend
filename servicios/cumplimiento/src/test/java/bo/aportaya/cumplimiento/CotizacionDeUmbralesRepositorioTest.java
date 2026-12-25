package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.RecibirOperacionUif.Resultado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 102 · con que cotizacion se mide una operacion en bolivianos. El dia 0 es el 2026-11-10. Valores sinteticos. */
class CotizacionDeUmbralesRepositorioTest extends EscenarioDeUmbrales {

    private String conQue(UUID id) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT concat_ws(' ', monto_equivalente_usd, tipo_cambio_aplicado, cotizacion_fecha, cotizacion_fuente)
                          FROM cumplimiento.operacion_evaluada_uif WHERE transaccion_id = ?
                        """,
                        id)
                .get(0, String.class);
    }

    @Test
    @DisplayName("correcto: divide por la vigente y guarda cual fue; el acumulado usa lo ya medido, no lo recalcula")
    void vigente() {
        cotizacion("2026-11-09", "10.00", "BCB");
        cotizacion("2026-11-11", "5.00", "BCB");
        UUID antes = confirmar("RECARGA", "9999.00", "BOB", mediodia(0));
        avisar(antes);
        assertThat(conQue(antes)).isEqualTo("999.90 10.000000 2026-11-09 BCB");
        assertThat(registradas("PCC-01")).isEmpty();
        UUID despues = confirmar("RECARGA", "100.00", "BOB", mediodia(1));
        avisar(despues);
        assertThat(conQue(despues)).isEqualTo("20.00 5.000000 2026-11-11 BCB");
        assertThat(registradas("PCC-01")).containsExactly(despues);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                         WHERE transaccion_id = ? AND tipo_cambio_aplicado = 5 AND monto_equivalente_usd = 20
                           AND monto_acumulado_ventana = 1019.90
                        """,
                        despues))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: a los cinco dias todavia mide; a los seis queda pendiente y se mide sola al llegar una nueva")
    void vencida() {
        cotizacion("2026-11-05", "6.96", "BCB");
        UUID quinto = confirmar("RECARGA", "696.00", "BOB", mediodia(0));
        assertThat(avisar(quinto)).isEqualTo(Resultado.EVALUADA);
        UUID sexto = confirmar("RECARGA", "9000.00", "BOB", mediodia(1));
        assertThat(avisar(sexto)).isEqualTo(Resultado.PENDIENTE);
        assertThat(estado(sexto)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
        assertThat(conQue(sexto)).isEmpty();
        // Una posterior a la operacion no sirve: ese dia no existia.
        cotizacion("2026-11-12", "6.96", "BCB");
        puestaAlDia().ejecutar();
        assertThat(estado(sexto)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
        cotizacion("2026-11-11", "7.00");
        puestaAlDia().ejecutar();
        assertThat(estado(sexto)).isEqualTo("EVALUADA");
        assertThat(conQue(sexto)).isEqualTo("1285.71 7.000000 2026-11-11 MANUAL");
        assertThat(registradas("PCC-01")).containsExactly(sexto);
    }

    @Test
    @DisplayName("invalido: ni la inversa, ni otra fuente, ni otra moneda sirven: queda pendiente")
    void noSirven() {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio (moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES ('BOB', 'USD', '2026-11-10', 0.143678, 'MANUAL', now()), ('USD', 'BOB', '2026-11-10', 6.96, 'PROVEEDOR', now())
                """);
        UUID carga = confirmar("RECARGA", "9000.00", "BOB", mediodia(0));
        assertThat(avisar(carga)).isEqualTo(Resultado.PENDIENTE);
        assertThat(estado(carga)).isEqualTo("PENDIENTE_TIPO_CAMBIO");
    }

    @Test
    @DisplayName("una operacion en dolares no usa cotizacion y se mide aunque no haya ninguna")
    void enDolares() {
        UUID carga = confirmar("RECARGA", "1000.00", "USD", mediodia(0));
        assertThat(avisar(carga)).isEqualTo(Resultado.EVALUADA);
        assertThat(conQue(carga)).isEqualTo("1000.00 1.000000");
    }
}
