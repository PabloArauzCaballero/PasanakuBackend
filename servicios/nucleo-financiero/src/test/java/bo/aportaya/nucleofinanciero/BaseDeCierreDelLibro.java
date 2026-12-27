package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.CU51EjecutarCierreDiario;
import bo.aportaya.nucleofinanciero.aplicacion.CU51EjecutarCierreDiario.EntradaCierre;
import bo.aportaya.nucleofinanciero.aplicacion.CU51EjecutarCierreDiario.SalidaCierre;
import bo.aportaya.nucleofinanciero.infraestructura.CierreDiarioRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.ConciliacionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-51 con el rol real de la base, sobre movimientos con hora. Los dias son de 2023: los demas cierres de prueba usan dias
 * contados desde hoy, y un saldo diario no se puede borrar.
 */
abstract class BaseDeCierreDelLibro extends BaseDeExtracto {

    protected static Datos datos;
    protected static CU51EjecutarCierreDiario cierre;
    protected static TransactionTemplate propia;
    protected ContextoSesion contabilidad;

    @BeforeAll
    static void armarCierre() {
        dueno.execute(
                """
                INSERT INTO catalogo.tipo_cambio (moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES ('BOB', 'USD', DATE '2023-01-01', 6.96, 'MANUAL', now()) ON CONFLICT DO NOTHING
                """);
        var fuente = ComoElServicio.conRol("svc_nucleo_financiero");
        datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        cierre = new CU51EjecutarCierreDiario(
                datos,
                new CierreDiarioRepositorio(),
                new ConciliacionRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
        propia = new TransactionTemplate(new DataSourceTransactionManager(fuente));
    }

    @BeforeEach
    void preparar() {
        contabilidad = sesion(fixtura.usuario(), "BACKOFFICE");
        dueno.execute("DELETE FROM nucleo_financiero.cierre_diario");
    }

    @AfterEach
    void limpiarCierres() {
        dueno.execute("DELETE FROM nucleo_financiero.cierre_diario");
    }

    protected SalidaCierre cerrar(String dia) {
        return propia.execute(t -> cierre.ejecutar(
                new EntradaCierre(
                        LocalDate.parse(dia),
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        BigDecimal.ZERO,
                        Optional.empty(),
                        0,
                        0,
                        true),
                contabilidad));
    }

    protected static Persona personaDesde(String fechaYHora) {
        Persona p = persona();
        fixtura.abiertaDesde(p.cuenta(), enLaPaz(fechaYHora));
        return p;
    }

    /** «disponible|retenido|movimientos» de ese dia; vacio si la cuenta no se sello. */
    protected static List<String> sellado(UUID cuenta, String dia) {
        return dueno.fetch(
                        """
                        SELECT saldo_disponible || '|' || saldo_retenido || '|' || cantidad_movimientos
                          FROM nucleo_financiero.saldo_diario_billetera
                         WHERE cuenta_billetera_id = ? AND fecha = CAST(? AS date)
                        """,
                        cuenta,
                        dia)
                .getValues(0, String.class);
    }
}
