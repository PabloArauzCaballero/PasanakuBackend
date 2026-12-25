package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.IngresoAlFondo;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.AporteAplicado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.Resultado;
import bo.aportaya.garantia.aplicacion.IngresoAlFondo.TransaccionReversada;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lo comun de las pruebas de un recargo por mora y su reverso, que llegan por dos temas de Kafka sin orden entre ellos.
 * Contra PostgreSQL real y con el rol del servicio (ADR-093); {@code dslFixtura} siembra y mira como dueno.
 */
abstract class BaseDeRecargoYReverso extends BaseDeGarantia {

    protected static final DataSource SERVICIO = ComoElServicio.conRol("svc_garantia");
    protected static final TransactionTemplate COMO_SERVICIO =
            new TransactionTemplate(new DataSourceTransactionManager(SERVICIO));

    protected final IngresoAlFondo ingreso = new IngresoAlFondo(
            new Datos(DSL.using(new TransactionAwareDataSourceProxy(SERVICIO), SQLDialect.POSTGRES)),
            new FondoRepositorio(),
            Reloj.delSistema());

    protected static org.jooq.DSLContext comoElServicio() {
        return DSL.using(SERVICIO, SQLDialect.POSTGRES);
    }

    protected record Caso(UUID grupo, UUID fondo, AporteAplicado recargo, TransaccionReversada reverso) {}

    protected Caso caso() {
        return caso(Moneda.BOB);
    }

    protected Caso caso(Moneda moneda) {
        var escenario = fixtura.escenario(fixtura.usuario());
        UUID fondo = fixtura.fondo(escenario.grupoId(), "200.00");
        var recargo = new AporteAplicado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                escenario.grupoId(),
                Dinero.de("25.00", moneda),
                "FONDO_GARANTIA");
        return new Caso(escenario.grupoId(), fondo, recargo, reversoDe(recargo.transaccionId()));
    }

    protected static TransaccionReversada reversoDe(UUID original) {
        return new TransaccionReversada(
                UUID.randomUUID(), UUID.randomUUID(), original, UUID.randomUUID(), Optional.of("OBLIGACION_APORTE"));
    }

    protected Resultado anotar(AporteAplicado e) {
        return COMO_SERVICIO.execute(t -> ingreso.anotar(e));
    }

    protected Resultado revertir(TransaccionReversada e) {
        return COMO_SERVICIO.execute(t -> ingreso.revertir(e));
    }

    /** El cierre de todos los casos: 200, un recargo, un ajuste, y la cadena de saldos que cierra con la cabecera. */
    protected void quedaComoSiNada(Caso c) {
        assertThat((BigDecimal) dslFixtura.fetchValue(
                        "SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo()))
                .isEqualByComparingTo("200.00");
        var movimientos = dslFixtura.fetch(
                """
                SELECT tipo, monto, saldo_resultante, referencia_id FROM garantia.movimiento_fondo
                 WHERE fondo_id = ? AND tipo IN ('RECARGO_MORA', 'AJUSTE_CONTABLE') ORDER BY tipo DESC
                """,
                c.fondo());
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos.getValues("tipo", String.class)).containsExactly("RECARGO_MORA", "AJUSTE_CONTABLE");
        assertThat(movimientos.getValues("monto", BigDecimal.class))
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("25"), new BigDecimal("25"));
        assertThat(movimientos.getValues("saldo_resultante", BigDecimal.class))
                .usingElementComparator(BigDecimal::compareTo)
                .containsExactly(new BigDecimal("225"), new BigDecimal("200"));
        assertThat(movimientos.getValues("referencia_id", UUID.class))
                .containsExactly(c.recargo().transaccionId(), c.reverso().transaccionReversoId());
    }
}
