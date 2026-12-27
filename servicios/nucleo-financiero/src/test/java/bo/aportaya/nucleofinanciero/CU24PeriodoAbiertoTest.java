package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDelPeriodoRepositorio;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-CTB-01 · el asiento automatico no conoce el periodo contable (es del ERP) y nacia sin el: entraba en un mes cerrado y
 * ningun cierre ni balance lo sumaba. La base le pone el que le toca. Todo con el rol real del servicio, que no lee {@code erp}.
 */
class CU24PeriodoAbiertoTest extends BaseDeCU24 {

    private static final AtomicInteger ANIO = new AtomicInteger(1980); // ya terminaron (R-CTB-17)

    private int anio;
    private UUID ejercicio;
    private UUID debe;
    private UUID haber;

    @BeforeEach
    void ejercicio() {
        anio = ANIO.incrementAndGet();
        ejercicio = UUID.randomUUID();
        dsl.execute(
                "INSERT INTO erp.ejercicio_fiscal (id, anio, fecha_inicio, fecha_fin, estado) VALUES (?, ?, ?::date, ?::date, 'ABIERTO')",
                ejercicio,
                anio,
                anio + "-01-01",
                anio + "-12-31");
        debe = cuenta("ACTIVO", "DEUDORA");
        haber = cuenta("PASIVO", "ACREEDORA");
    }

    private UUID cuenta(String tipo, String naturaleza) {
        String codigo = "P." + UUID.randomUUID().toString().substring(0, 12);
        fixtura.cuentaDeMovimiento(codigo, tipo, naturaleza, "BOB");
        return dsl.fetchOne("SELECT id FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", codigo)
                .get(0, UUID.class);
    }

    private UUID periodo(int mes, String estado) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO erp.periodo_contable (id, ejercicio_fiscal_id, mes, fecha_inicio, fecha_fin, estado)
                VALUES (?, ?, ?, make_date(?, ?, 1), (make_date(?, ?, 1) + interval '1 month - 1 day')::date, ?)
                """,
                id,
                ejercicio,
                mes,
                anio,
                mes,
                anio,
                mes,
                estado);
        return id;
    }

    /** Un asiento cuadrado, sin periodo, escrito por {@code svc_nucleo_financiero}. No confirma. */
    private UUID asentar(Connection c, String fecha) throws SQLException {
        UUID id = UUID.randomUUID();
        try (var st = c.createStatement()) {
            st.execute("SET LOCAL ROLE svc_nucleo_financiero");
        }
        try (var ps = c.prepareStatement(
                """
                INSERT INTO nucleo_financiero.asiento_contable (id, fecha, glosa, origen_tipo, origen_id, estado)
                VALUES (?, ?, 'Prueba de periodo', 'AJUSTE', gen_random_uuid(), 'CONFIRMADO')
                """)) {
            ps.setObject(1, id);
            ps.setObject(2, OffsetDateTime.parse(anio + "-" + fecha));
            ps.execute();
        }
        try (var ps = c.prepareStatement(
                """
                INSERT INTO nucleo_financiero.movimiento_contable (asiento_id, cuenta_id, debe, haber, moneda, descripcion)
                VALUES (?, ?, 7, 0, 'BOB', 'x'), (?, ?, 0, 7, 'BOB', 'x')
                """)) {
            ps.setObject(1, id);
            ps.setObject(2, debe);
            ps.setObject(3, id);
            ps.setObject(4, haber);
            ps.execute();
        }
        return id;
    }

    private static Connection conexion() throws SQLException {
        Connection c = bo.aportaya.plataforma.pruebas.BaseDePrueba.conexion();
        c.setAutoCommit(false);
        return c;
    }

    private UUID asentarYConfirmar(String fecha) throws SQLException {
        try (var c = conexion()) {
            UUID id = asentar(c, fecha);
            c.commit();
            return periodoDe(id);
        }
    }

    private static String estadoDe(UUID periodo) {
        return dsl.fetchOne("SELECT estado FROM erp.periodo_contable WHERE id = ?", periodo)
                .get(0, String.class);
    }

    private static UUID periodoDe(UUID asiento) {
        return dsl.fetchOne("SELECT periodo_contable_id FROM nucleo_financiero.asiento_contable WHERE id = ?", asiento)
                .get(0, UUID.class);
    }

    private static final String EN_CIERRE =
            "UPDATE erp.periodo_contable SET estado = 'EN_CIERRE', cierre_en_curso = gen_random_uuid() WHERE id = ?";
    private static final String CONSTANCIA =
            "INSERT INTO erp.cierre_periodo_contable (periodo_contable_id, cerrado_en, cerrado_por, total_debe, total_haber) VALUES (?, ?, ?, 0, 0)";
    private static final String CERRADO =
            "UPDATE erp.periodo_contable SET estado = 'CERRADO', cierre_en_curso = NULL WHERE id = ?";

    /** Los tres pasos que exige R-CTB-17: en cierre, constancia y cerrado. No confirma. */
    private void cerrar(Connection c, UUID periodo, String cuando) throws SQLException {
        UUID quien = new FixturaDeBilletera(dsl).usuario();
        ejecutar(c, EN_CIERRE, periodo);
        ejecutar(c, CONSTANCIA, periodo, OffsetDateTime.parse(cuando), quien);
        ejecutar(c, CERRADO, periodo);
    }

    private static void ejecutar(Connection c, String sql, Object... parametros) throws SQLException {
        try (var ps = c.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                ps.setObject(i + 1, parametros[i]);
            }
            ps.execute();
        }
    }

    @Test
    @DisplayName("cuadre: correcto y limite: el mes es el de La Paz, hasta el ultimo segundo del dia 31")
    void elPeriodoDeSuFecha() throws SQLException {
        UUID enero = periodo(1, "ABIERTO");
        UUID febrero = periodo(2, "ABIERTO");

        assertThat(asentarYConfirmar("01-15T12:00:00-04:00")).isEqualTo(enero);
        // 23:59:59 del 31 en La Paz ya es 1 de febrero en UTC.
        assertThat(asentarYConfirmar("02-01T03:59:59Z")).isEqualTo(enero);
        assertThat(asentarYConfirmar("02-01T04:00:00Z")).isEqualTo(febrero);
    }

    @Test
    @DisplayName("cuadre: mes cerrado: va al siguiente abierto, y el total del mes cerrado no cambia")
    void elMesCerradoNoRecibeNada() throws SQLException {
        UUID enero = periodo(1, "ABIERTO");
        asentarYConfirmar("01-10T12:00:00-04:00");
        sellar(enero, anio + "-02-05T10:00:00-04:00");
        periodo(2, "CERRADO");
        UUID marzo = periodo(3, "ABIERTO");

        assertThat(asentarYConfirmar("01-20T12:00:00-04:00")).isEqualTo(marzo);
        var total = new LibroDelPeriodoRepositorio().totales(dsl, enero);
        assertThat(total).singleElement().satisfies(t -> assertThat(t.debe()).isEqualByComparingTo("7.00"));
    }

    @Test
    @DisplayName(
            "cuadre: sin periodo para esa fecha, o sin ninguno abierto despues, la operacion no se frena y queda sin periodo")
    void sinPeriodo() throws SQLException {
        assertThat(asentarYConfirmar("06-15T12:00:00-04:00")).isNull();
        periodo(6, "CERRADO");
        try (var c = conexion();
                var st = c.createStatement()) {
            // Se deshace: los periodos abiertos de las demas pruebas no se tocan.
            st.execute(
                    "UPDATE erp.periodo_contable SET estado = 'EN_CIERRE', cierre_en_curso = gen_random_uuid() WHERE estado = 'ABIERTO'");
            UUID asiento = asentar(c, "06-15T12:00:00-04:00");
            try (var ps = c.prepareStatement(
                    "SELECT periodo_contable_id FROM nucleo_financiero.asiento_contable WHERE id = ?")) {
                ps.setObject(1, asiento);
                var r = ps.executeQuery();
                assertThat(r.next()).isTrue();
                assertThat(r.getObject(1)).isNull();
            }
            c.rollback();
        }
    }

    /** El debe del periodo, leido con el rol del servicio, como lo pide el ERP. */
    private static BigDecimal totalDe(UUID periodo) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_nucleo_financiero");
            return new LibroDelPeriodoRepositorio()
                    .totales(dsl, periodo).stream()
                            .map(LibroDelPeriodoRepositorio.Total::debe)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
        });
    }

    private void sellar(UUID periodo, String cuando) throws SQLException {
        try (var c = conexion()) {
            cerrar(c, periodo, cuando);
            c.commit();
        }
    }

    @Test
    @DisplayName(
            "cuadre: los asientos viejos sin periodo se suman en el de su fecha, y cerrar meses despues no los cambia de lugar")
    void losViejosSeUbicanPorFecha() throws SQLException {
        // Antes de que exista el periodo: nacen sin el, como todos los anteriores a este cambio.
        assertThat(asentarYConfirmar("01-10T12:00:00-04:00")).isNull();
        assertThat(asentarYConfirmar("01-31T23:59:59-04:00")).isNull();
        UUID enero = periodo(1, "ABIERTO");
        UUID febrero = periodo(2, "ABIERTO");

        assertThat(totalDe(enero)).isEqualByComparingTo("14.00");
        assertThat(totalDe(febrero)).isEqualByComparingTo("0");
        sellar(enero, anio + "-02-05T10:00:00-04:00");
        assertThat(totalDe(enero)).isEqualByComparingTo("14.00");
        sellar(febrero, anio + "-03-05T10:00:00-04:00");
        assertThat(totalDe(febrero)).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("rechaza: no se cierra un mes con asientos que ningun periodo contiene; al abrir el que falta, si")
    void noSeCierraConHuecos() throws SQLException {
        assertThat(asentarYConfirmar("01-10T12:00:00-04:00")).isNull();
        UUID febrero = periodo(2, "ABIERTO");
        String cuando = anio + "-03-05T10:00:00-04:00";

        assertThatThrownBy(() -> sellar(febrero, cuando)).hasMessageContaining("R-CTB-20");
        periodo(1, "ABIERTO");
        sellar(febrero, cuando);
        assertThat(estadoDe(febrero)).isEqualTo("CERRADO");
    }

    @Test
    @DisplayName("concurrencia: el cierre espera al asiento en curso")
    void elCierreEspera() throws Exception {
        UUID enero = periodo(1, "ABIERTO");
        periodo(2, "ABIERTO");
        try (var plata = conexion();
                var cierre = conexion()) {
            UUID asiento = asentar(plata, "01-31T23:00:00-04:00");
            var cerrando = CompletableFuture.runAsync(() -> {
                try {
                    cerrar(cierre, enero, anio + "-02-05T10:00:00-04:00");
                    cierre.commit();
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            });
            esperarUnBloqueo();
            assertThat(cerrando).isNotDone();
            plata.commit();
            cerrando.get(20, TimeUnit.SECONDS);
            assertThat(periodoDe(asiento)).isEqualTo(enero);
        }
    }

    @Test
    @DisplayName("concurrencia: el asiento que espera a un cierre cae en el mes siguiente")
    void elAsientoEspera() throws Exception {
        UUID enero = periodo(1, "ABIERTO");
        UUID febrero = periodo(2, "ABIERTO");
        try (var cierre = conexion()) {
            cerrar(cierre, enero, anio + "-02-05T10:00:00-04:00");
            var asentando = CompletableFuture.supplyAsync(() -> {
                try {
                    return asentarYConfirmar("01-31T23:00:00-04:00");
                } catch (SQLException e) {
                    throw new IllegalStateException(e);
                }
            });
            esperarUnBloqueo();
            assertThat(asentando).isNotDone();
            cierre.commit();
            assertThat(asentando.get(20, TimeUnit.SECONDS)).isEqualTo(febrero);
        }
    }

    /** Hasta que la otra conexion quede esperando la fila del periodo: se espera la condicion, no un tiempo. */
    private static void esperarUnBloqueo() {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (dsl.fetchCount(org.jooq.impl.DSL.table("pg_locks"), org.jooq.impl.DSL.condition("NOT granted")) == 0) {
            assertThat(System.nanoTime()).as("nadie quedo esperando").isLessThan(limite);
            Thread.onSpinWait();
        }
    }
}
