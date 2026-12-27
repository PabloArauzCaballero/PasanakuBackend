package bo.aportaya.notificaciones;

import static bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.recursoDelPedido;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AdaptadoresConectados;
import bo.aportaya.notificaciones.aplicacion.GobernarProveedores;
import bo.aportaya.notificaciones.aplicacion.GobernarProveedores.Pedido;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Accion;
import bo.aportaya.notificaciones.dominio.GobiernoDeProveedor.Cambio;
import bo.aportaya.notificaciones.infraestructura.CambioDeProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.EvidenciaDeStepUpJwt;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.util.Locale;
import java.util.UUID;
import javax.sql.DataSource;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** Lo común de las pruebas de R-NOT-05: dos operadores, un proveedor sintético y un doble declarado de identidad. */
abstract class BaseDeCambiosDeProveedor extends BaseDeNotificaciones {

    /** El código bajo prueba entra con el rol de producción (ADR-093); {@code dslFixtura} siembra y mira como dueño. */
    private static final DataSource SERVICIO = ComoElServicio.conRol("svc_notificaciones");

    protected static final DSLContext DSL_SERVICIO =
            DSL.using(new TransactionAwareDataSourceProxy(SERVICIO), SQLDialect.POSTGRES);
    protected static final TransactionTemplate COMO_SERVICIO =
            new TransactionTemplate(new DataSourceTransactionManager(SERVICIO));

    protected static final EmisorDeEvidenciaDeOperador IDENTIDAD = new EmisorDeEvidenciaDeOperador();

    protected final GobernarProveedores gobierno = gobierno(true);

    /** {@code simuladorAdmitido}: true en local y test; false en producción. */
    protected GobernarProveedores gobierno(boolean simuladorAdmitido) {
        return new GobernarProveedores(
                new Datos(DSL_SERVICIO),
                new CambioDeProveedorRepositorio(),
                new EvidenciaDeStepUpJwt(IDENTIDAD.decodificador(), "aportaya-notificaciones"),
                new AdaptadoresConectados("simulado", false, "simulado", simuladorAdmitido),
                Reloj.delSistema());
    }

    protected final ContextoSesion ana = operador();
    protected final ContextoSesion beto = operador();
    protected UUID proveedor;
    protected String codigo;

    protected static ContextoSesion operador() {
        return ContextoSesion.de(
                UUID.randomUUID(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    @BeforeEach
    void sembrar() {
        codigo = "PRV_" + SufijoUnico.nuevo().toUpperCase(Locale.ROOT);
        proveedor = nuevo(codigo, "SMS");
    }

    protected static UUID nuevo(String codigo, String canales) {
        return dslFixtura
                .fetchOne(
                        """
                        INSERT INTO notificaciones.proveedor_mensajeria (codigo, nombre, canales_soportados, url_base,
                          referencia_credenciales, limite_mensajes_por_segundo, prioridad, activo, salud_porcentaje)
                        VALUES (?, 'Sintetico', ?, 'https://proveedor.invalid', 'SECRETO_DE_PRUEBA', 1, 50, true, 100)
                        RETURNING id
                        """,
                        codigo,
                        canales)
                .get("id", UUID.class);
    }

    @AfterEach
    void limpiar() {
        dslFixtura.execute("ALTER TABLE notificaciones.evidencia_step_up_mensajeria DISABLE TRIGGER USER");
        dslFixtura.execute("DELETE FROM notificaciones.evidencia_step_up_mensajeria");
        dslFixtura.execute("ALTER TABLE notificaciones.evidencia_step_up_mensajeria ENABLE TRIGGER USER");
        dslFixtura.execute("ALTER TABLE notificaciones.cambio_proveedor DISABLE TRIGGER USER");
        dslFixtura.execute("DELETE FROM notificaciones.cambio_proveedor");
        dslFixtura.execute("ALTER TABLE notificaciones.cambio_proveedor ENABLE TRIGGER USER");
        dslFixtura.execute("DELETE FROM notificaciones.proveedor_mensajeria WHERE codigo LIKE 'PRV\\_%'");
        fixtura.limpiar();
    }

    protected Cambio proponer(ContextoSesion quien, Accion accion, Integer prioridad, String evidencia, UUID clave) {
        return COMO_SERVICIO.execute(t -> gobierno.proponer(
                new Pedido(proveedor, accion, prioridad, " Mantenimiento del operador ", evidencia), clave, quien));
    }

    protected Cambio proponer(ContextoSesion quien, Accion accion, Integer prioridad) {
        return proponer(quien, accion, prioridad, firma(quien, accion, prioridad), UUID.randomUUID());
    }

    /** El segundo factor de quien propone ese pedido sobre {@link #proveedor}. */
    protected String firma(ContextoSesion quien, Accion accion, Integer prioridad) {
        return IDENTIDAD.correcta(quien.usuarioId(), recursoDelPedido(proveedor, accion, prioridad));
    }

    protected Cambio aprobar(ContextoSesion quien, UUID cambio) {
        return aprobar(quien, cambio, IDENTIDAD.correcta(quien.usuarioId(), cambio));
    }

    protected Cambio aprobar(ContextoSesion quien, UUID cambio, String evidencia) {
        return COMO_SERVICIO.execute(t -> gobierno.aprobar(cambio, evidencia, quien));
    }

    protected Object deLaBase(String columna) {
        return dslFixtura
                .fetchOne("SELECT activo, prioridad FROM notificaciones.proveedor_mensajeria WHERE id = ?", proveedor)
                .get(columna);
    }

    protected static void rechaza(String esperado, ThrowingCallable acto) {
        assertThatThrownBy(acto)
                .extracting(e -> ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(esperado);
    }
}
