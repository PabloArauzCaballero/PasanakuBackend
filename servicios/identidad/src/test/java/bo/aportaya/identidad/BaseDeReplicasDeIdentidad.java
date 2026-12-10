package bo.aportaya.identidad;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.CodigosDeDesafioEnBase;
import bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio;
import bo.aportaya.identidad.infraestructura.DesafioLocal;
import bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.SecretoDeInvitacion;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El armado de DOS replicas de identidad contra la MISMA base (PostgreSQL real) para las pruebas del estado de seguridad del
 * step-up (F1.L4.M16/M17). El canal de correo y el correo verificado son dobles declarados; la base, el emisor y los dos
 * adaptadores son los reales.
 */
abstract class BaseDeReplicasDeIdentidad {

    protected static final String PEPPER = "pepper-de-prueba-de-al-menos-32-caracteres";
    protected static final String DESTINO = "ana@example.com";
    protected static final String PACTO = "contratos/pactos/nucleo-financiero-identidad-step-up-ligado-al-retiro.json";

    protected static DSLContext dsl;
    protected static TransactionTemplate transaccion;
    protected static FixturaDeIdentidad fixtura;
    protected static AccesoRepositorio accesos;
    protected static CorreoDeAccesoRepositorio correos;

    @BeforeAll
    static void armarReplicas() {
        var contenedor = BaseDePrueba.contenedor();
        DataSource fuente = new DriverManagerDataSource(
                contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(TransaccionesDePrueba.gestor(fuente));
        fixtura = new FixturaDeIdentidad(dsl);
        PoliticaDeSegundoFactor.sembrar(dsl);
        accesos = mock(AccesoRepositorio.class);
        when(accesos.factorActivo(any(), any())).thenReturn(Optional.of("CORREO"));
        when(accesos.factorReinscritoDesde(any(), any(), any())).thenReturn(false);
        // El correo verificado de la persona: lo que el alta confirma. Doble declarado; el envio real es del canal.
        correos = mock(CorreoDeAccesoRepositorio.class);
        when(correos.correoVerificadoDe(any(), any())).thenReturn(Optional.of(DESTINO));
    }

    /** Una replica de identidad: su propio {@code DesafioLocal} y su propio {@code CU04StepUp}, sobre la misma base. */
    protected record Replica(DesafioLocal factor, CU04StepUp stepUp, CorreoEnMemoria correo) {}

    protected static Replica replica(Reloj reloj) {
        var correo = new CorreoEnMemoria();
        var factor = new DesafioLocal(correo, new CodigosDeDesafioEnBase(dsl, new SecretoDeInvitacion(PEPPER)), reloj);
        var stepUp = new CU04StepUp(
                new Datos(dsl),
                accesos,
                factor,
                new EmisorDeAcceso("", ""),
                new Outbox("identidad"),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24),
                new DesafiosDeStepUpRepositorio(),
                reloj,
                correos);
        return new Replica(factor, stepUp, correo);
    }

    /**
     * {@code CU04StepUp.verificar} declara {@code noRollbackFor = ErrorDeNegocio}: un codigo malo se rechaza PERO el consumo
     * del desafio se confirma. {@code TransactionTemplate} no aplica reglas de rollback, asi que se emula: el rechazo se
     * atrapa dentro de la transaccion (que confirma) y se vuelve a lanzar despues.
     */
    protected static CU04StepUp.Evidencia verificarComoEnProduccion(
            CU04StepUp stepUp, UUID desafioId, String codigo, ContextoSesion ctx) {
        var rechazo = new AtomicReference<ErrorDeNegocio>();
        var evidencia = transaccion.execute(t -> {
            try {
                return stepUp.verificar(desafioId, codigo, ctx);
            } catch (ErrorDeNegocio rechazado) {
                rechazo.set(rechazado);
                return null;
            }
        });
        if (rechazo.get() != null) {
            throw rechazo.get();
        }
        return evidencia;
    }

    protected static ContextoSesion como(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    protected static UUID persona() {
        return fixtura.usuario("+5917" + ThreadLocalRandom.current().nextInt(1_000_000, 9_999_999));
    }
}
