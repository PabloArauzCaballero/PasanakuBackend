package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * CU-100 · concurrencia real entre el cierre y el libro: dos conexiones, cada una con el rol de su servicio. El asiento lo
 * escribe {@code svc_nucleo_financiero}; el cierre, {@code svc_erp}.
 */
class CU100AsientoEnCursoTest extends BaseDeErp {

    // Rango propio: los ejercicios viven en el mismo contenedor que el resto de las pruebas de erp.
    private static final AtomicInteger ANIO = new AtomicInteger(4600);
    private static final AtomicInteger NUMERO = new AtomicInteger(70_460_000);

    private final int anio = ANIO.incrementAndGet();
    private final ContextoSesion ctx = contextoDe(fixtura.usuario());
    private final UUID caja = fixtura.cuenta("1101-" + anio, "ACTIVO", "DEUDORA");
    private final UUID ingreso = fixtura.cuenta("4101-" + anio, "INGRESO", "ACREEDORA");
    private final UUID enero = enero();

    private UUID enero() {
        UUID ejercicio =
                transaccion.execute(t -> periodoCU.abrirEjercicio(anio, ctx)).ejercicioId();
        return dslFixtura
                .fetchOne("SELECT id FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = 1", ejercicio)
                .get(0, UUID.class);
    }

    private void asiento(Connection libro, String monto) {
        var comoLibro = DSL.using(libro, SQLDialect.POSTGRES);
        UUID id = UUID.randomUUID();
        comoLibro.execute(
                """
                INSERT INTO nucleo_financiero.asiento_contable
                    (id, numero, fecha, glosa, origen_tipo, origen_id, periodo_contable_id, estado, registrado_por)
                VALUES (?, ?, now(), 'En curso', 'AJUSTE', gen_random_uuid(), ?, 'CONFIRMADO', ?)
                """,
                id,
                (long) NUMERO.incrementAndGet(),
                enero,
                ctx.usuarioId());
        comoLibro.execute(
                """
                INSERT INTO nucleo_financiero.movimiento_contable (id, asiento_id, cuenta_id, debe, haber, descripcion)
                VALUES (gen_random_uuid(), ?, ?, ?::numeric, 0, 'Debe'), (gen_random_uuid(), ?, ?, 0, ?::numeric, 'Haber')
                """,
                id,
                caja,
                monto,
                id,
                ingreso,
                monto);
    }

    private boolean elCierreEspera() {
        return dslFixtura
                        .fetchOne(
                                """
                                SELECT count(*)::int FROM pg_stat_activity
                                 WHERE wait_event_type = 'Lock' AND query LIKE '%SET estado = ''EN_CIERRE''%'
                                """)
                        .get(0, Integer.class)
                > 0;
    }

    @ParameterizedTest(name = "el asiento en curso se confirma = {0}")
    @ValueSource(booleans = {true, false})
    @DisplayName("concurrencia: el cierre espera al asiento en curso y sella lo que el libro tiene")
    void esperaAlAsientoEnCurso(boolean seConfirma) throws Exception {
        fixtura.asiento(enero, caja, ingreso, "100.00", ctx.usuarioId());

        try (Connection libroAbierto =
                ComoElServicio.conRol("svc_nucleo_financiero").getConnection()) {
            libroAbierto.setAutoCommit(false);
            asiento(libroAbierto, "777.00");
            var cierre = CompletableFuture.supplyAsync(
                    () -> periodoCU.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx));
            long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (!elCierreEspera() && !cierre.isDone() && System.nanoTime() < limite) {
                Thread.onSpinWait();
            }
            terminar(libroAbierto, seConfirma);

            var salida = cierre.get(30, TimeUnit.SECONDS);
            assertThat(salida.totalDebe()).isEqualByComparingTo(seConfirma ? "877.00" : "100.00");
            assertThat(libro.saldosDelPeriodo(enero)
                            .orElseThrow()
                            .totales()
                            .get(0)
                            .debe())
                    .isEqualByComparingTo(salida.totalDebe());
        }
    }

    private static void terminar(Connection conexion, boolean seConfirma) throws SQLException {
        if (seConfirma) {
            conexion.commit();
        } else {
            conexion.rollback();
        }
    }

    @Test
    @DisplayName("concurrencia: cuatro asientos a la vez y un cierre, lo sellado es siempre lo que quedo en el libro")
    void rafaga() throws Exception {
        fixtura.asiento(enero, caja, ingreso, "100.00", ctx.usuarioId());
        var asientos = new java.util.ArrayList<CompletableFuture<Boolean>>();
        for (int i = 0; i < 4; i++) {
            asientos.add(CompletableFuture.supplyAsync(this::unAsiento));
        }
        var cierre =
                CompletableFuture.supplyAsync(() -> periodoCU.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx));

        var salida = cierre.get(30, TimeUnit.SECONDS);
        int entraron = 0;
        for (var asiento : asientos) {
            entraron += asiento.get(30, TimeUnit.SECONDS) ? 1 : 0;
        }

        assertThat(salida.totalDebe()).isEqualByComparingTo(Integer.toString(100 + 10 * entraron));
        assertThat(libro.saldosDelPeriodo(enero).orElseThrow().totales().get(0).debe())
                .isEqualByComparingTo(salida.totalDebe());
    }

    /** Falso si la base lo rechazo por entrar con el mes ya tomado. */
    private boolean unAsiento() {
        try (Connection conexion =
                ComoElServicio.conRol("svc_nucleo_financiero").getConnection()) {
            conexion.setAutoCommit(false);
            asiento(conexion, "10.00");
            conexion.commit();
            return true;
        } catch (org.jooq.exception.DataAccessException rechazo) {
            assertThat(rechazo).hasMessageContaining("R-CTB-01");
            return false;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
