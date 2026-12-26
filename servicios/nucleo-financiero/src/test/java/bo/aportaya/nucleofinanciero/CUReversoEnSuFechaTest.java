package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.IndicadoresDelMayorRepositorio.Total;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · un reverso entra en los tableros el dia en que ocurre: lo ya publicado del dia de la operacion no cambia. */
class CUReversoEnSuFechaTest extends BaseDeAportes {

    /** Un mes propio, sin ningun otro asiento. */
    private static final PeriodoDeTablero DEL_REVERSO = PeriodoDeTablero.de("1905-02");

    private final IndicadoresDelMayorRepositorio mayor = new IndicadoresDelMayorRepositorio();

    private <T> T leer(Function<DSLContext, T> que) {
        var sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> new Datos(dsl).conContexto(sistema, que::apply));
    }

    private Total aportes(PeriodoDeTablero periodo) {
        return leer(d -> mayor.porTipoDeTransaccion(d, "APORTE_A_GRUPO", periodo.rango(), Moneda.BOB));
    }

    private long personas(PeriodoDeTablero periodo) {
        return leer(d -> mayor.personasPorTipo(d, "APORTE_A_GRUPO", periodo.rango(), Moneda.BOB))
                .total();
    }

    /** El contra-asiento que escribe CU-24, con otra fecha. */
    private void reversarEl(String fecha, UUID transaccionId) {
        transaccion.executeWithoutResult(t -> {
            UUID contra = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                           (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    SELECT ?, CAST(? AS timestamptz), 'Reverso de prueba', origen_tipo, gen_random_uuid(), 'REVERSADO', id
                      FROM nucleo_financiero.asiento_contable WHERE origen_id = ? AND estado = 'CONFIRMADO'
                    """,
                    contra,
                    fecha,
                    transaccionId);
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_contable
                           (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                    SELECT gen_random_uuid(), ?, m.cuenta_id, m.haber, m.debe, m.moneda, 'Reverso de prueba'
                      FROM nucleo_financiero.movimiento_contable m
                      JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                     WHERE a.origen_id = ? AND a.estado = 'CONFIRMADO'
                    """,
                    contra,
                    transaccionId);
        });
    }

    @Test
    @DisplayName("reverso tardío: resta en el mes del reverso y deja igual el día de la operación")
    void restaCuandoOcurre() {
        var hoy = PeriodoDeTablero.dia(LocalDate.now(ZoneId.of("America/La_Paz")));
        UUID tx = procesar(cobrado(aporte("1000.00"), "137.50")).transaccionId().orElseThrow();
        Total antes = aportes(hoy);

        reversarEl("1905-02-10 12:00:00-04", tx);

        assertThat(aportes(hoy)).isEqualTo(antes);
        Total delReverso = aportes(DEL_REVERSO);
        assertThat(delReverso.total().monto()).isEqualByComparingTo("-137.50");
        assertThat(delReverso.casos()).isEqualTo(1);
        assertThat(personas(DEL_REVERSO))
                .as("a quien solo se le reversó algo de otro mes no cuenta: sumando los dos meses se cancela")
                .isZero();
    }

    @Test
    @DisplayName("reverso dentro del mismo período: el importe se anula y la persona deja de contar")
    void anuladaDentroDelPeriodo() {
        UUID tx = UUID.randomUUID();
        UUID real =
                procesar(cobrado(aporte("1000.00"), "80.00")).transaccionId().orElseThrow();
        var abril = PeriodoDeTablero.de("1905-04");
        // Un asiento de abril de 1905 que apunta a la transaccion real, para tener persona.
        transaccion.executeWithoutResult(t -> {
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado)
                    VALUES (?, TIMESTAMPTZ '1905-04-03 12:00:00-04', 'Prueba de tablero', 'AJUSTE', ?, 'CONFIRMADO')
                    """,
                    tx,
                    real);
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_contable
                           (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                    SELECT gen_random_uuid(), ?, m.cuenta_id, m.debe, m.haber, m.moneda, 'Prueba de tablero'
                      FROM nucleo_financiero.movimiento_contable m
                      JOIN nucleo_financiero.asiento_contable a ON a.id = m.asiento_id
                     WHERE a.origen_id = ? AND a.id <> ?
                    """,
                    tx,
                    real,
                    tx);
        });
        assertThat(personas(abril)).isEqualTo(1);
        assertThat(leer(d -> mayor.personasPorTipo(d, "APORTE_A_GRUPO", abril.rango(), Moneda.BOB))
                        .margen())
                .as("la billetera del grupo no es otra persona")
                .isEqualByComparingTo("0");
        assertThat(aportes(abril).total().monto()).isEqualByComparingTo("80.00");

        transaccion.executeWithoutResult(t -> {
            UUID contra = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.asiento_contable
                           (id, fecha, glosa, origen_tipo, origen_id, estado, asiento_reversa_id)
                    VALUES (?, TIMESTAMPTZ '1905-04-20 12:00:00-04', 'Prueba de tablero', 'AJUSTE', gen_random_uuid(),
                            'REVERSADO', ?)
                    """,
                    contra,
                    tx);
            dsl.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_contable
                           (id, asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                    SELECT gen_random_uuid(), ?, cuenta_id, haber, debe, moneda, 'Prueba de tablero'
                      FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?
                    """,
                    contra,
                    tx);
        });
        assertThat(personas(abril)).isZero();
        assertThat(aportes(abril).total().monto()).isEqualByComparingTo("0");
    }
}
