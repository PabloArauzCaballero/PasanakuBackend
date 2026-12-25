package bo.aportaya.garantia;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU29DevolverFondo;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.CU67DisolverGrupo;
import bo.aportaya.garantia.aplicacion.FirmezaDelExpediente;
import bo.aportaya.garantia.aplicacion.InterruptorDeReemplazoYDisolucion;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.BitacoraDeGarantia;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.DisolucionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.garantia.infraestructura.GestionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/** El armado del carril de garantia, con las piezas construidas a mano. */
abstract class BaseDeGarantia {

    /** Plazos y politicas: son configuracion, no constantes del negocio. */
    protected static final Duration PLAZO_DE_DESCARGO = Duration.ofDays(5);

    protected static final int DIAS_PARA_EXIGIR_LA_DEUDA = 30;
    protected static final int ANIOS_DE_PRESCRIPCION = 5;

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static TransactionTemplate transaccionDelDueno;
    protected static FixturaDeGarantia fixtura;
    protected static FixturaDeDeudor fixturaDeDeudor;
    protected static Consumidos consumidos;

    /** Plazo para apelar un descargo rechazado: es configuracion, como el de descargo. */
    protected static final Duration PLAZO_DE_APELACION = Duration.ofDays(5);

    /**
     * El reloj de CU-27 y de la apelacion: el del sistema mas un desplazamiento. Por omision va despues del plazo de
     * descargo, asi los expedientes de las pruebas «viejas» de CU-27 estan FIRMES (H3.S6.M1) sin tocar la base; las
     * pruebas de firmeza fijan su propio desplazamiento.
     */
    protected static final RelojAjustable RELOJ = new RelojAjustable();

    /** Todos los dias cuentan: estas pruebas no dependen de en que dia de la semana corren. */
    protected static final bo.aportaya.plataforma.dominio.CalendarioHabil SIN_FERIADOS = fecha -> false;

    protected static final class RelojAjustable implements Reloj {
        private volatile Duration desplazamiento = Duration.ZERO;

        void desplazar(Duration d) {
            this.desplazamiento = d;
        }

        @Override
        public Instant ahora() {
            return Reloj.delSistema().ahora().plus(desplazamiento);
        }
    }

    protected static ApelacionDelDescargo apelacionCU;
    protected static FirmezaDelExpediente firmeza;
    /** CU-25 con {@code notificaciones} confirmando el aviso en el acto (doble, regla 65): ver {@link ConElAvisoGuardado}. */
    protected static CU25DeclararIncumplimiento expedienteCU;
    /** CU-25 a secas: nadie confirma el aviso. */
    protected static CU25DeclararIncumplimiento expedienteSinAvisoCU;

    protected static RegistrarAvisoGuardado avisosCU;
    protected static CU27RestringirDeudor restriccionCU;
    protected static CU29DevolverFondo devolucionCU;
    /** DOBLE de `grupos` (regla 65): responde el titular, o «no se sabe», o cae. No es el colaborador real. */
    protected static final TitularesDeEnsayo titulares = new TitularesDeEnsayo();

    /** Prendido solo en las pruebas: el flujo completo se sigue ejercitando aunque en los entornos este apagado. */
    protected static final InterruptorDeReemplazoYDisolucion PRENDIDO = new InterruptorDeReemplazoYDisolucion(true);

    protected static CU66ReemplazarParticipante reemplazoCU;
    protected static CU67DisolverGrupo disolucionCU;

    @BeforeAll
    static void armar() {
        DataSource fuente = ComoElServicio.conRol("svc_garantia");
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        DataSource dueno = ComoElServicio.dueno();
        dslFixtura = DSL.using(new TransactionAwareDataSourceProxy(dueno), SQLDialect.POSTGRES);
        transaccionDelDueno = new TransactionTemplate(new DataSourceTransactionManager(dueno));
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        fixtura = new FixturaDeGarantia(dslFixtura);
        fixturaDeDeudor = new FixturaDeDeudor(dslFixtura);
        consumidos = new Consumidos("garantia");

        Datos datos = new Datos(dsl);
        Outbox outbox = new Outbox("garantia");
        var expedientes = new ExpedienteRepositorio();
        var fondos = new FondoRepositorio();
        var deudas = new DeudaRepositorio();
        var gestion = new GestionRepositorio();

        var apelaciones = new ApelacionRepositorio();
        avisosCU = new RegistrarAvisoGuardado(datos, expedientes, apelaciones, Reloj.delSistema(), SIN_FERIADOS, 5, 5);
        expedienteSinAvisoCU =
                new CU25DeclararIncumplimiento(datos, expedientes, outbox, Reloj.delSistema(), SIN_FERIADOS, 5, 5);
        expedienteCU = new ConElAvisoGuardado(datos, expedientes, outbox, avisosCU);
        firmeza = new FirmezaDelExpediente(expedientes, apelaciones);
        apelacionCU =
                new ApelacionDelDescargo(datos, expedientes, apelaciones, firmeza, outbox, RELOJ, Duration.ofDays(5));
        restriccionCU = new CU27RestringirDeudor(datos, gestion, fondos, deudas, expedientes, outbox, RELOJ, firmeza);
        devolucionCU = new CU29DevolverFondo(datos, fondos, outbox, Reloj.delSistema(), titulares);
        reemplazoCU = new CU66ReemplazarParticipante(
                datos,
                gestion,
                fondos,
                deudas,
                expedientes,
                outbox,
                RELOJ,
                firmeza,
                new BitacoraDeGarantia(),
                PRENDIDO);
        disolucionCU = new CU67DisolverGrupo(datos, new DisolucionRepositorio(), outbox, Reloj.delSistema(), PRENDIDO);
    }

    @BeforeEach
    void relojPorOmision() {
        RELOJ.desplazar(PLAZO_DE_DESCARGO.plusDays(1));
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

    protected String rechazaLaBase(String sql, Object... parametros) {
        try {
            transaccionDelDueno.execute(estado -> {
                dslFixtura.execute(sql, parametros);
                estado.setRollbackOnly();
                return null;
            });
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    /** Doble de {@code TitularDelParticipante}: por omision cada participante tiene un usuario estable. */
    protected static final class TitularesDeEnsayo
            implements bo.aportaya.garantia.dominio.puertos.TitularDelParticipante {
        private final java.util.Set<UUID> ausentes = java.util.concurrent.ConcurrentHashMap.newKeySet();
        private volatile boolean caido;

        public static UUID usuarioEsperadoDe(UUID participanteId) {
            return UUID.nameUUIDFromBytes(
                    ("titular-" + participanteId).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }

        public void sinTitular(UUID participanteId) {
            ausentes.add(participanteId);
        }

        public void caido() {
            caido = true;
        }

        public void restablecer() {
            ausentes.clear();
            caido = false;
        }

        @Override
        public java.util.Optional<UUID> usuarioDe(UUID participanteId) {
            if (caido) {
                throw new IllegalStateException("grupos caido (doble)");
            }
            return ausentes.contains(participanteId)
                    ? java.util.Optional.empty()
                    : java.util.Optional.of(usuarioEsperadoDe(participanteId));
        }
    }

    /** La apertura automatica (R19-02) sobre los datos que se le den: el dueno o el rol del servicio. */
    protected static bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente aperturaDelExpediente(
            Datos datos) {
        var repositorio = new ExpedienteRepositorio();
        var outbox = new Outbox("garantia");
        return new bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente(
                datos,
                new CU25DeclararIncumplimiento(datos, repositorio, outbox, Reloj.delSistema(), SIN_FERIADOS, 5, 5),
                repositorio,
                outbox,
                Reloj.delSistema());
    }

    /** Doble de aportes: la cuota del aviso se sigue debiendo tal cual. */
    protected static bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora sigueDebiendo(
            bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora c) {
        return id -> deuda(c, c.montoPendiente().toString(), c.diasMora());
    }

    protected static bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Resultado deuda(
            bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora c, String saldo, int dias) {
        return bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Resultado.de(
                new bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora.Lectura(
                        c.obligacionId(),
                        c.grupoId(),
                        c.periodoId(),
                        c.cupoId(),
                        c.participanteId(),
                        bo.aportaya.plataforma.dominio.Dinero.de(
                                saldo, c.montoPendiente().moneda()),
                        dias));
    }
}
