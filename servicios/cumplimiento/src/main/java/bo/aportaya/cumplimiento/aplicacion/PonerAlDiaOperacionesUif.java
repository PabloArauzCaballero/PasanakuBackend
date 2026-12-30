package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro;
import bo.aportaya.cumplimiento.dominio.OperacionesDelLibro.Operacion;
import bo.aportaya.cumplimiento.infraestructura.MedicionCorregidaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionEvaluadaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Que ninguna operacion quede sin evaluar: recorre el libro por secuencia y evalua lo que no haya llegado por aviso (un
 * mensaje perdido, el servicio caido, la cola muerta), y despues reintenta las pendientes. Antes de todo, vuelve a medir lo que se
 * habia medido con una cotizacion que ya no es la de su dia (R-UIF-23).
 *
 * <p>Recuerda hasta donde confirmo en la propia tabla ({@code cotejada_en}) y vuelve a mirar un margen hacia atras, porque
 * dos transacciones pueden confirmarse en un orden distinto al de su secuencia. Repetir no duplica. Cada operacion va en su
 * transaccion: una que falla no frena a las demas.
 */
@Service
public class PonerAlDiaOperacionesUif {

    public record Salida(int cotejadas, int recuperadas, int resueltas, int corregidas, int fallidas) {}

    private static final Logger LOG = LoggerFactory.getLogger(PonerAlDiaOperacionesUif.class);

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final OperacionesDelLibro libro;
    private final OperacionEvaluadaRepositorio evaluadas;
    private final MedicionCorregidaRepositorio correcciones;
    private final EvaluarOperacionUif motor;
    private final int vigenciaEnDias;
    private final Reloj reloj;
    private final Duration margen;
    private final int porPagina;
    private final int paginasPorCorrida;

    /**
     * Desde que carga de cotizaciones falta mirar si hay que volver a medir. Vive en memoria: al arrancar se mira todo una vez, asi
     * ninguna correccion se pierde; despues solo lo cargado desde la ultima pasada completa, con el margen hacia atras.
     */
    private volatile OffsetDateTime revisadoHasta;

    public PonerAlDiaOperacionesUif(
            Datos datos,
            TransactionTemplate transaccion,
            OperacionesDelLibro libro,
            OperacionEvaluadaRepositorio evaluadas,
            MedicionCorregidaRepositorio correcciones,
            EvaluarOperacionUif motor,
            Reloj reloj,
            @Value("${cumplimiento.umbrales-uif.cotizacion.vigencia-dias}") int vigenciaEnDias,
            @Value("${cumplimiento.umbrales-uif.margen}") Duration margen,
            @Value("${cumplimiento.umbrales-uif.por-pagina}") int porPagina,
            @Value("${cumplimiento.umbrales-uif.paginas-por-corrida}") int paginasPorCorrida) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.libro = libro;
        this.evaluadas = evaluadas;
        this.correcciones = correcciones;
        this.motor = motor;
        this.vigenciaEnDias = vigenciaEnDias;
        this.reloj = reloj;
        this.margen = margen;
        this.porPagina = porPagina;
        this.paginasPorCorrida = paginasPorCorrida;
    }

    public Salida ejecutar() {
        ContextoSesion ctx = RecibirOperacionUif.contexto(UUID.randomUUID());
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        Correcciones corregidas = volverAMedir(ctx);
        long desde = leer(ctx, dsl -> evaluadas.cursor(dsl, ahora.minus(margen)));
        int cotejadas = 0;
        int recuperadas = 0;
        int fallidas = 0;
        for (int pagina = 0; pagina < paginasPorCorrida; pagina++) {
            List<Operacion> operaciones = libro.despuesDe(desde, porPagina);
            for (Operacion operacion : operaciones) {
                try {
                    boolean avanza = fallidas == 0;
                    var salida = transaccion.execute(t -> {
                        var hecha = motor.evaluar(operacion, ctx);
                        if (avanza) {
                            datos.conContexto(ctx, dsl -> evaluadas.cotejar(dsl, operacion.transaccionId(), ahora));
                        }
                        return hecha;
                    });
                    cotejadas++;
                    recuperadas += salida == EvaluarOperacionUif.Salida.YA_ESTABA ? 0 : 1;
                } catch (RuntimeException noSePudo) {
                    LOG.warn(
                            "una operacion no se pudo evaluar: {}",
                            noSePudo.getClass().getSimpleName());
                    // Las siguientes se evaluan igual, pero ya no mueven el cursor: la proxima corrida vuelve a esta.
                    fallidas++;
                }
            }
            if (operaciones.size() < porPagina) {
                break;
            }
            desde = operaciones.getLast().secuencia();
        }
        return new Salida(
                cotejadas,
                recuperadas,
                resolverPendientes(ctx),
                corregidas.operaciones(),
                fallidas + corregidas.fallidas());
    }

    private record Correcciones(int operaciones, int fallidas) {}

    /** Una persona por transaccion: la que falla queda para la proxima corrida y no frena a las demas. */
    private Correcciones volverAMedir(ContextoSesion ctx) {
        int operaciones = 0;
        int fallidas = 0;
        OffsetDateTime inicio = reloj.ahora().atOffset(ZoneOffset.UTC);
        int tope = porPagina * paginasPorCorrida;
        List<UUID> titulares =
                leer(ctx, dsl -> correcciones.titularesPorCorregir(dsl, vigenciaEnDias, revisadoHasta, tope));
        for (UUID titular : titulares) {
            try {
                operaciones += transaccion.execute(t -> motor.corregir(titular, ctx));
            } catch (RuntimeException noSePudo) {
                LOG.warn(
                        "no se pudo volver a medir a una persona: {}",
                        noSePudo.getClass().getSimpleName());
                fallidas++;
            }
        }
        // Con alguna fallida o con mas de las que entran, la marca no avanza: la proxima corrida las vuelve a
        // encontrar.
        if (fallidas == 0 && titulares.size() < tope) {
            revisadoHasta = inicio.minus(margen);
        }
        return new Correcciones(operaciones, fallidas);
    }

    private int resolverPendientes(ContextoSesion ctx) {
        int resueltas = 0;
        long desde = 0;
        for (int pagina = 0; pagina < paginasPorCorrida; pagina++) {
            long inicio = desde;
            List<Operacion> pendientes = leer(ctx, dsl -> evaluadas.pendientes(dsl, inicio, porPagina));
            for (Operacion pendiente : pendientes) {
                try {
                    var salida = transaccion.execute(t -> motor.evaluar(pendiente, ctx));
                    resueltas += salida == EvaluarOperacionUif.Salida.EVALUADA ? 1 : 0;
                } catch (RuntimeException noSePudo) {
                    // Sigue pendiente: la cuenta la alarma y la proxima corrida la vuelve a tomar.
                    LOG.warn(
                            "una operacion pendiente no se pudo evaluar: {}",
                            noSePudo.getClass().getSimpleName());
                }
            }
            if (pendientes.size() < porPagina) {
                break;
            }
            desde = pendientes.getLast().secuencia();
        }
        return resueltas;
    }

    private <T> T leer(ContextoSesion ctx, java.util.function.Function<org.jooq.DSLContext, T> consulta) {
        return transaccion.execute(t -> datos.conContexto(ctx, consulta::apply));
    }
}
