package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.AvisosDelCiclo;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.aplicacion.CU81ProgramarRecordatorios;
import bo.aportaya.notificaciones.aplicacion.CU82ProcesarRespuesta;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.aplicacion.DespachoDeAviso;
import bo.aportaya.notificaciones.aplicacion.EncoladoDeEnvio;
import bo.aportaya.notificaciones.aplicacion.RespaldoDeCanales;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.PlantillaRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProgramacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.RespuestaRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado del carril de notificaciones, con las piezas construidas a mano. */
abstract class BaseDeNotificaciones {

    protected static final String SECRETO_WEBHOOK = "secreto-de-prueba-solo-para-pruebas";
    protected static final int UMBRAL_DE_SALUD = 70;
    protected static final int MAX_INTENTOS = 5;

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static FixturaDeNotificaciones fixtura;
    protected static Consumidos consumidos;

    protected static CU80DespacharNotificacion despachoCU;
    protected static DespachoDeAviso despachoDeAviso;
    protected static AvisosDelCiclo avisosDelCiclo;
    protected static CU81ProgramarRecordatorios recordatoriosCU;
    protected static CU82ProcesarRespuesta respuestaCU;
    protected static CU83DespacharLote loteCU;
    protected static AdaptadorEspia adaptador;

    /**
     * El adaptador simulado, que ademas **cuenta**.
     *
     * <p>El default del proyecto es el simulador: nada sale de verdad. Contar los
     * envios es lo que permite afirmar «el proveedor recibio exactamente un mensaje»,
     * que es un criterio de aceptacion y no una suposicion.
     */
    protected static final class AdaptadorEspia implements AdaptadorMensajeria {
        final List<String> enviados = new ArrayList<>();
        /** La clave de idempotencia con que salio cada envio, en el mismo orden que {@link #enviados}. */
        final List<String> claves = new ArrayList<>();

        Set<String> proveedoresQueFallan = Set.of();

        @Override
        public Resultado enviar(
                String proveedorCodigo, Canal canal, String destinatario, UUID envioId, String claveIdempotencia) {
            claves.add(claveIdempotencia);
            enviados.add(proveedorCodigo + ":" + envioId);
            return proveedoresQueFallan.contains(proveedorCodigo)
                    ? new Resultado(false, null, "PROVEEDOR_CAIDO")
                    : new Resultado(true, "msg-" + envioId, null);
        }

        void reiniciar() {
            enviados.clear();
            claves.clear();
            proveedoresQueFallan = Set.of();
        }
    }

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_notificaciones");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(ComoElServicio.dueno(), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeNotificaciones(dslFixtura);
        consumidos = new Consumidos("notificaciones");
        adaptador = new AdaptadorEspia();

        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("notificaciones");
        var notificaciones = new NotificacionRepositorio();
        var supresiones = new SupresionRepositorio();

        // Los tres encendidos por omision. WhatsApp y SMS quedan apagados:
        // encenderlos aca seria hacer en una prueba lo que el contrato prohibe.
        despachoDeAviso = new DespachoDeAviso(
                notificaciones,
                new PlantillaRepositorio(),
                supresiones,
                new EncoladoDeEnvio(new EnvioRepositorio(), new ProveedorRepositorio(), UMBRAL_DE_SALUD, MAX_INTENTOS),
                outbox,
                Set.of(Canal.IN_APP, Canal.CORREO, Canal.PUSH));
        despachoCU = new CU80DespacharNotificacion(
                datos,
                notificaciones,
                supresiones,
                despachoDeAviso,
                Reloj.delSistema(),
                new VentanaDeEnvio(LocalTime.of(0, 0), LocalTime.of(23, 59)));
        avisosDelCiclo = new AvisosDelCiclo(datos, notificaciones, despachoCU, "notificaciones");

        recordatoriosCU =
                new CU81ProgramarRecordatorios(datos, new ProgramacionRepositorio(), outbox, Reloj.delSistema());

        respuestaCU = new CU82ProcesarRespuesta(
                datos,
                new RespuestaRepositorio(),
                supresiones,
                consumidos,
                outbox,
                Reloj.delSistema(),
                SECRETO_WEBHOOK,
                java.time.Duration.ofMinutes(5));

        loteCU = new CU83DespacharLote(
                datos,
                new EnvioRepositorio(),
                new ProveedorRepositorio(),
                outbox,
                Reloj.delSistema(),
                UMBRAL_DE_SALUD,
                java.time.Duration.ofMinutes(60),
                java.time.Duration.ofMinutes(2),
                java.time.Duration.ofSeconds(2),
                adaptador,
                new DataSourceTransactionManager(fuente),
                new RespaldoDeCanales(notificaciones, despachoCU, Reloj.delSistema()),
                MedicionDePrueba.nueva());
    }

    protected ContextoSesion contexto() {
        return ContextoSesion.de(
                fixtura.usuario(), "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    protected ContextoSesion contextoDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    /** La sesion del backoffice y de las cuentas de servicio. */
    protected ContextoSesion operador(UUID usuarioId) {
        return ComoElServicio.operador(contextoDe(usuarioId));
    }

    /** La de los trabajos con reloj y de los avisos que llegan por evento: no hay una persona detras. */
    protected static ContextoSesion delSistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    /** Las piezas que reciben el {@code DSLContext} trabajan dentro de la sesion que ya abrio quien las llama. */
    protected static <T> T enSesion(ContextoSesion ctx, Function<DSLContext, T> trabajo) {
        return transaccion.execute(e -> new Datos(dsl).conContexto(ctx, trabajo));
    }

    protected int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
    }

    /** La base acepto la escritura: se deshace igual. */
    private static final class Deshacer extends RuntimeException {}

    protected String rechazaLaBase(String sql, Object... parametros) {
        try {
            // Como el dueno, para llegar a la restriccion que se prueba y no quedarse en la politica de fila.
            dslFixtura.transaction(t -> {
                t.dsl().execute(sql, parametros);
                throw new Deshacer();
            });
            return "";
        } catch (Deshacer aceptada) {
            return "";
        } catch (RuntimeException e) {
            Throwable raiz = e;
            while (raiz.getCause() != null && raiz.getCause() != raiz) {
                raiz = raiz.getCause();
            }
            return String.valueOf(raiz.getMessage());
        }
    }
}
