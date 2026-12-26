package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo;
import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.erp.dominio.LibroContable;
import bo.aportaya.erp.infraestructura.PeriodoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-100 · R-CTB-17: el mes deja de recibir asientos ANTES de leer sus totales. Con el rol real del servicio y SIN una
 * transaccion por fuera, que es como lo llama el controlador: cada paso se confirma por separado.
 */
class CU100CierreEnTresPasosTest extends BaseDeErp {

    // Rango propio: los ejercicios viven en el mismo contenedor que el resto de las pruebas de erp.
    private static final AtomicInteger ANIO = new AtomicInteger(1940);

    private int anio;
    private ContextoSesion ctx;
    private UUID enero;
    private UUID caja;
    private UUID ingreso;

    @BeforeEach
    void escenario() {
        anio = ANIO.incrementAndGet();
        ctx = contextoDe(fixtura.usuario());
        UUID ejercicio =
                transaccion.execute(t -> periodoCU.abrirEjercicio(anio, ctx)).ejercicioId();
        enero = dslFixtura
                .fetchOne("SELECT id FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = 1", ejercicio)
                .get(0, UUID.class);
        caja = fixtura.cuenta("1101-" + anio, "ACTIVO", "DEUDORA");
        ingreso = fixtura.cuenta("4101-" + anio, "INGRESO", "ACREEDORA");
        fixtura.asiento(enero, caja, ingreso, "1500.00", ctx.usuarioId());
    }

    /** El libro de ensayo, con algo que pasa justo antes de que responda. */
    private CU100AbrirCerrarPeriodo mientrasLee(Runnable suceso) {
        return cu100(
                new LibroContable() {
                    @Override
                    public Optional<SaldosDelPeriodo> saldosDelPeriodo(UUID periodoId) {
                        suceso.run();
                        return libro.saldosDelPeriodo(periodoId);
                    }

                    @Override
                    public Optional<Map<UUID, Boolean>> cuentasDeMovimiento(Collection<UUID> cuentaIds) {
                        return libro.cuentasDeMovimiento(cuentaIds);
                    }

                    @Override
                    public Optional<java.util.List<CuentaDeGasto>> cuentasDeGasto(String moneda) {
                        return libro.cuentasDeGasto(moneda);
                    }
                },
                DESPUES_DE_TODO);
    }

    private CU100AbrirCerrarPeriodo cu100(LibroContable conLibro, Reloj reloj) {
        return new CU100AbrirCerrarPeriodo(
                new Datos(dsl),
                new PeriodoRepositorio(),
                conLibro,
                new Outbox("erp"),
                reloj,
                transaccion.getTransactionManager());
    }

    private String estado() {
        return dslFixtura
                .fetchOne("SELECT estado FROM erp.periodo_contable WHERE id = ?", enero)
                .get(0, String.class);
    }

    private int constancias() {
        return contar("SELECT count(*)::int FROM erp.cierre_periodo_contable WHERE periodo_contable_id = ?", enero);
    }

    private static void assertCodigo(Throwable e, String codigo) {
        assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo(codigo);
    }

    @Test
    @DisplayName(
            "Dado un período que se está cerrando · Cuando llega un asiento mientras se leen los totales · Entonces"
                    + " la base lo rechaza y lo sellado es lo que tiene el libro")
    void asientoEnElMedio() {
        var rechazo = new Throwable[1];
        var cu100 = mientrasLee(() -> {
            try {
                fixtura.asiento(enero, caja, ingreso, "250.00", ctx.usuarioId());
            } catch (RuntimeException e) {
                rechazo[0] = e;
            }
        });

        var salida = cu100.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx);

        assertThat(rechazo[0]).isNotNull().hasMessageContaining("R-CTB-01");
        assertThat(salida.totalDebe()).isEqualByComparingTo("1500.00");
        assertThat(libro.saldosDelPeriodo(enero).orElseThrow().totales().get(0).debe())
                .isEqualByComparingTo(salida.totalDebe());
        assertThat(estado()).isEqualTo("CERRADO");
    }

    @Test
    @DisplayName("concurrencia: otro cierre se adelanta mientras se leen los totales, uno sella y el otro recibe"
            + " CIERRE_DESPLAZADO")
    void otroCierreSeAdelanta() {
        var cu100 = mientrasLee(() -> periodoCU.cerrarPeriodo(new EntradaCierre(enero, "El que se adelanta"), ctx));

        assertThatThrownBy(() -> cu100.cerrarPeriodo(new EntradaCierre(enero, "El que llega tarde"), ctx))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertCodigo(e, "AP-CU100-09"));
        assertThat(constancias()).isEqualTo(1);
        assertThat(estado()).isEqualTo("CERRADO");
    }

    @Test
    @DisplayName("compensacion: si el libro no responde, el periodo vuelve a ABIERTO y admite asientos otra vez")
    void vuelveAAbierto() {
        var cu100 = mientrasLee(() -> {
            assertThat(estado()).isEqualTo("EN_CIERRE");
            throw new IllegalStateException("libro caido de ensayo");
        });

        assertThatThrownBy(() -> cu100.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx))
                .hasMessageContaining("libro caido de ensayo");
        assertThat(estado()).isEqualTo("ABIERTO");
        assertThat(constancias()).isZero();
        fixtura.asiento(enero, caja, ingreso, "250.00", ctx.usuarioId());
    }

    @Test
    @DisplayName("reintento: un cierre que se corto a la mitad se retoma y sella una sola vez")
    void seRetoma() {
        dsl.execute(
                "UPDATE erp.periodo_contable SET estado = 'EN_CIERRE', cierre_en_curso = ? WHERE id = ?",
                UUID.randomUUID(),
                enero);

        periodoCU.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx);

        assertThat(estado()).isEqualTo("CERRADO");
        assertThat(constancias()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un período que todavía no terminó · Cuando Contabilidad solicita el cierre · Entonces el sistema"
            + " devuelve PERIODO_SIN_TERMINAR y el período sigue abierto")
    void mesSinTerminar() {
        // 03:59 UTC del 1 de febrero todavia es 31 de enero en La Paz.
        var enElUltimoDia = cu100(libro, Reloj.fijo(Instant.parse(anio + "-02-01T03:59:00Z")));
        assertThatThrownBy(() -> enElUltimoDia.cerrarPeriodo(new EntradaCierre(enero, "Antes de tiempo"), ctx))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> assertCodigo(e, "AP-CU100-11"));
        assertThat(estado()).isEqualTo("ABIERTO");

        cu100(libro, Reloj.fijo(Instant.parse(anio + "-02-01T04:00:00Z")))
                .cerrarPeriodo(new EntradaCierre(enero, "Primer dia habilitado"), ctx);
        assertThat(estado()).isEqualTo("CERRADO");
    }

    @Test
    @DisplayName("rechaza por R-CTB-17")
    void rechazaRCTB17() {
        // Saltear el cierre: sin pasar por EN_CIERRE, sin constancia.
        assertThat(rechazaLaBase("UPDATE erp.periodo_contable SET estado = 'CERRADO' WHERE id = ?", enero))
                .contains("R-CTB-17");
        assertThat(rechazaLaBase("UPDATE erp.periodo_contable SET estado = 'EN_CIERRE' WHERE id = ?", enero))
                .contains("R-CTB-17");
        dsl.execute(
                "UPDATE erp.periodo_contable SET estado = 'EN_CIERRE', cierre_en_curso = ? WHERE id = ?",
                UUID.randomUUID(),
                enero);
        String cerrar = "UPDATE erp.periodo_contable SET estado = 'CERRADO', cierre_en_curso = NULL WHERE id = ?";
        assertThat(rechazaLaBase(cerrar, enero)).contains("R-CTB-17").contains("constancia");
    }

    @Test
    @DisplayName("rechaza por R-CTB-17 sellar un mes sin terminar, aunque el servicio diga que ya pasó")
    void rechazaElMesFuturo() {
        UUID ejercicio =
                transaccion.execute(t -> periodoCU.abrirEjercicio(3600, ctx)).ejercicioId();
        UUID futuro = dslFixtura
                .fetchOne("SELECT id FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = 1", ejercicio)
                .get(0, UUID.class);

        // El reloj de ensayo del servicio marca el año 9000: solo el de la base sabe que ese mes no empezó.
        assertThatThrownBy(() -> periodoCU.cerrarPeriodo(new EntradaCierre(futuro, "Adelantado"), ctx))
                .rootCause()
                .hasMessageContaining("R-CTB-17")
                .hasMessageContaining("no terminó");
        assertThat(contar(
                        "SELECT count(*)::int FROM erp.cierre_periodo_contable WHERE periodo_contable_id = ?", futuro))
                .isZero();
    }

    @Test
    @DisplayName("rechaza por R-CTB-17 reabrir un período cerrado")
    void rechazaReabrir() {
        periodoCU.cerrarPeriodo(new EntradaCierre(enero, "Cierre"), ctx);

        assertThat(rechazaLaBase("UPDATE erp.periodo_contable SET estado = 'ABIERTO' WHERE id = ?", enero))
                .contains("R-CTB-17");
    }
}
