package bo.aportaya.aportes;

import bo.aportaya.aportes.aplicacion.CU100RecibirWebhookPasarela;
import bo.aportaya.aportes.aplicacion.CU19AprobarReembolso;
import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago;
import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU99ActivarProveedor;
import bo.aportaya.aportes.aplicacion.CU99EnrutarProveedor;
import bo.aportaya.aportes.aplicacion.CanalesDeReembolso;
import bo.aportaya.aportes.aplicacion.DevolucionDeUnPago;
import bo.aportaya.aportes.aplicacion.InteresEnElReembolso;
import bo.aportaya.aportes.dominio.ProveedorDeSecretoWebhook;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.DisputaPagoRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.aportes.infraestructura.ProveedorPagoRepositorio;
import bo.aportaya.aportes.infraestructura.WebhookRepositorio;
import bo.aportaya.aportes.infraestructura.pasarela.simulada.InterpreteDeWebhookJson;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado del carril de aportes, con las piezas construidas a mano. */
abstract class BaseDeAportes {

    protected static final int UMBRAL_DE_SALUD = 70;

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static FixturaDeAportes fixtura;
    protected static Consumidos consumidos;

    protected static CU21CobrarAporte cobroCU;
    protected static bo.aportaya.aportes.aplicacion.AcreditacionDeOrdenDeCobro acreditacionDeOrden;
    protected static bo.aportaya.aportes.aplicacion.PagosSinAplicar sinAplicar;
    protected static CU19ReembolsarPago reembolsoCU;
    protected static CU19AprobarReembolso aprobacionCU;
    /** Como nace: solo lo pagado con la billetera. */
    protected static final CanalesDeReembolso CANALES = new CanalesDeReembolso(false);

    protected static InteresEnElReembolso interesCU;
    protected static CU99EnrutarProveedor proveedorCU;
    protected static CU99ActivarProveedor activarProveedorCU;
    protected static CU100RecibirWebhookPasarela webhookCU;

    /** El mismo secreto que firma el doble de la pasarela en los tests (Q-02). */
    protected static final String SECRETO_DE_PRUEBA = "secreto-webhook-de-prueba-para-tests";

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_aportes");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeAportes(dslFixtura);
        consumidos = new Consumidos("aportes");

        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("aportes");
        var obligaciones = new ObligacionRepositorio();
        var pagos = new PagoRepositorio();

        cobroCU = new CobroConDebitoInmediato(
                datos, obligaciones, pagos, outbox, BaseDeCalendario.mora(Reloj.delSistema()), Reloj.delSistema());
        acreditacionDeOrden = new bo.aportaya.aportes.aplicacion.AcreditacionDeOrdenDeCobro(
                new bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio(), obligaciones, cobroCU, outbox);
        sinAplicar = new bo.aportaya.aportes.aplicacion.PagosSinAplicar(
                new bo.aportaya.aportes.infraestructura.PagoSinAplicarRepositorio(),
                new bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio(),
                acreditacionDeOrden,
                cobroCU,
                outbox);
        reembolsoCU = new CU19ReembolsarPago(
                datos,
                pagos,
                new DisputaPagoRepositorio(),
                obligaciones,
                consumidos,
                outbox,
                CANALES,
                Reloj.delSistema(),
                Duration.ofDays(7));
        // `grupos` es un doble declarado: contesta con la fila que sembro la fixtura.
        interesCU = new InteresEnElReembolso(
                datos, transaccion.getTransactionManager(), pagos, obligaciones, participante -> dslFixtura
                        .fetchOptional("SELECT usuario_id FROM grupos.participante WHERE id = ?", participante)
                        .map(f -> f.get("usuario_id", java.util.UUID.class)));
        aprobacionCU = new CU19AprobarReembolso(
                datos,
                pagos,
                obligaciones,
                interesCU,
                CANALES,
                outbox,
                new AuditoriaRepositorio(),
                new DevolucionDeUnPago(obligaciones, BaseDeCalendario.mora(Reloj.delSistema())),
                Reloj.delSistema(),
                transaccion.getTransactionManager());
        proveedorCU = new CU99EnrutarProveedor(
                datos, new ProveedorPagoRepositorio(), outbox, Reloj.delSistema(), UMBRAL_DE_SALUD);
        activarProveedorCU = new CU99ActivarProveedor(
                datos,
                new ProveedorPagoRepositorio(),
                new bo.aportaya.aportes.infraestructura.ProveedoresPorActivarRepositorio(),
                outbox,
                Reloj.delSistema());

        ProveedorDeSecretoWebhook secretoFijo = codigo -> Optional.of(SECRETO_DE_PRUEBA);
        webhookCU = new CU100RecibirWebhookPasarela(
                datos,
                new ProveedorPagoRepositorio(),
                new WebhookRepositorio(),
                pagos,
                secretoFijo,
                Reloj.delSistema(),
                new InterpreteDeWebhookJson(new ObjectMapper()),
                acreditacionDeOrden,
                sinAplicar);
    }

    protected ContextoSesion contextoDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    protected int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
    }

    protected String raizDe(Throwable e) {
        Throwable raiz = e;
        while (raiz.getCause() != null && raiz.getCause() != raiz) {
            raiz = raiz.getCause();
        }
        return String.valueOf(raiz.getMessage());
    }

    protected String rechazaLaBase(String sql) {
        try {
            transaccionDelDueno.execute(estado -> {
                dslFixtura.execute(sql);
                estado.setRollbackOnly();
                return null;
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    /** El alta de un proveedor hasta recibir cobros: uno lo da de alta y otra persona lo activa (R-TAR-34). */
    protected CU99EnrutarProveedor.SalidaAlta altaActiva(CU99EnrutarProveedor.EntradaAlta entrada, ContextoSesion ctx) {
        var alta = transaccion.execute(t -> proveedorCU.darDeAlta(entrada, ctx));
        var otra = contextoDe(fixtura.usuario());
        return transaccion.execute(t -> activarProveedorCU.activar(alta.proveedorId(), otra));
    }
}
