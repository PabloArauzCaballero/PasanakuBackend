package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.dominio.puertos.CodigoPorWhatsApp;
import bo.aportaya.identidad.infraestructura.VerificacionCelularRepositorio;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.identidad.dominio.ResultadoDeAutenticacion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-04 §2a · ADR-100 · el paso extra de quien no tiene OTRO canal (ni autenticador ni correo). Sin esto, claves malas ajenas
 * la dejaban fuera de un telefono nuevo: se pedia un codigo que no habia por donde mandar. Pide lo mismo que a los demas, la
 * clave y ademas algo que solo tiene ella: el numero que confirmo. No sirve para recuperar la clave ni confirma dinero.
 */
@Component
public class CodigoDeIngresoPorWhatsApp {

    private static final int HILOS = 2;
    private static final int COLA = 50;

    private final CodigoPorWhatsApp pasarela;
    private final SolicitarVerificacionCelular pedir;
    private final VerificacionCelularRepositorio repositorio;
    private final TransactionTemplate aparte;
    private final TransactionTemplate delIngreso;
    private final Executor ejecutor;

    public CodigoDeIngresoPorWhatsApp(
            CodigoPorWhatsApp pasarela,
            SolicitarVerificacionCelular pedir,
            VerificacionCelularRepositorio repositorio,
            PlatformTransactionManager transacciones) {
        this.pasarela = pasarela;
        this.pedir = pedir;
        this.repositorio = repositorio;
        this.delIngreso = new TransactionTemplate(transacciones);
        this.aparte = new TransactionTemplate(transacciones);
        this.aparte.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.ejecutor = new ThreadPoolExecutor(
                HILOS,
                HILOS,
                0,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(COLA),
                tarea -> {
                    Thread hilo = new Thread(tarea, "ingreso-whatsapp");
                    hilo.setDaemon(true);
                    return hilo;
                },
                // Cola llena: la persona pide otro. Rechazar con error contaria que la clave estaba bien.
                new ThreadPoolExecutor.DiscardPolicy());
    }

    /** El ingreso llego al codigo del celular: se deshace lo hecho y se pregunta a la pasarela sin transaccion. */
    static final class FaltaComprobarElCelular extends RuntimeException {
        private final transient String telefono;

        FaltaComprobarElCelular(String telefono) {
            super(null, null, false, false);
            this.telefono = telefono;
        }
    }

    /**
     * CU-04 §2a: una pasarela lenta no puede dejar abierta la transaccion del ingreso, con su candado de la persona. Si hace
     * falta comprobar, se deshace, se pregunta y se repite entero con la respuesta.
     */
    ResultadoDeAutenticacion sinLaPasarelaAdentro(
            EntradaAutenticacion entrada,
            OffsetDateTime ahora,
            Function<Optional<Boolean>, ResultadoDeAutenticacion> ingreso) {
        try {
            return delIngreso.execute(t -> ingreso.apply(Optional.empty()));
        } catch (FaltaComprobarElCelular falta) {
            boolean vale = validar(falta.telefono, entrada.factorPresentado().orElseThrow(), entrada, ahora);
            return delIngreso.execute(t -> ingreso.apply(Optional.of(vale)));
        }
    }

    /** El numero al que se le puede mandar: el que ella confirmo por WhatsApp. Vacio con el canal apagado. */
    Optional<String> telefonoConfirmado(DSLContext dsl, UUID usuario) {
        if (!pasarela.habilitado()) {
            return Optional.empty();
        }
        return repositorio.telefonoConfirmado(dsl, usuario);
    }

    /** Despues del commit y fuera del pedido, como el correo: la demora diria que la clave era buena. */
    void enviar(String telefono, EntradaAutenticacion entrada) {
        String ip = entrada.ip();
        String agente = entrada.agente();
        String traza = entrada.trazaId();
        DespuesDelCommit.ejecutar(
                "codigo del ingreso por WhatsApp",
                () -> ejecutor.execute(() -> {
                    try {
                        pedir.paraEntrar(telefono, ip, agente, contexto(traza));
                    } catch (ErrorDeNegocio topeOCaida) {
                        // Sin numero ni codigo en ningun registro (regla 90.2): la persona vuelve a pedirlo.
                    }
                }));
    }

    boolean validar(String telefono, String codigo, EntradaAutenticacion entrada, OffsetDateTime ahora) {
        var ctx = contexto(entrada.trazaId());
        // Cada anotacion en su transaccion: el turno de los topes no se retiene mientras contesta la pasarela.
        Optional<UUID> id = aparte.execute(t -> repositorio.ultimoEnviado(telefono, ahora, ctx));
        if (id.isEmpty()) {
            return false;
        }
        try {
            if (!aparte.execute(t -> repositorio.gastarIntentoDeIngreso(id.get(), telefono, ahora, ctx))) {
                return false;
            }
        } catch (ErrorDeNegocio tope) {
            // Decirlo contaria que la clave era buena: para quien pregunta es un codigo que no sirve.
            return false;
        }
        return switch (pasarela.comprobar(telefono, codigo)) {
            case CORRECTO ->
                aparte.execute(t -> repositorio.consumir(id.get(), entrada.ip(), entrada.agente(), ahora, ctx));
            case INCORRECTO -> anotar(id.get(), "CODIGO_INCORRECTO", entrada, ahora, ctx);
            case YA_NO_SIRVE -> anotar(id.get(), "EXPIRADO", entrada, ahora, ctx);
            case NO_DISPONIBLE -> {
                aparte.executeWithoutResult(t -> repositorio.devolverIntento(id.get(), ctx));
                yield false;
            }
        };
    }

    private boolean anotar(
            UUID id, String resultado, EntradaAutenticacion entrada, OffsetDateTime ahora, ContextoSesion ctx) {
        aparte.executeWithoutResult(
                t -> repositorio.registrarFallo(id, resultado, entrada.ip(), entrada.agente(), ahora, ctx));
        return false;
    }

    private static ContextoSesion contexto(String traza) {
        return ContextoSesion.deSistema(EntradaAutenticacion.PROCESO_INGRESO, new Traza(traza));
    }
}
