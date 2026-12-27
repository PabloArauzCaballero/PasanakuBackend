package bo.aportaya.transparencia.trabajos;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.transparencia.aplicacion.CU73VerificarCadena;
import bo.aportaya.transparencia.infraestructura.CadenaRepositorio;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-73 · Una vez por dia recalcula la cadena de todos los grupos. Antes solo se miraba cuando alguien consultaba la pagina
 * publica: una historia alterada podia pasar meses sin que nadie lo supiera. Cada rotura sale por
 * {@code transparencia.cadena_rota}, que abre un incidente.
 *
 * <p>Si algun grupo no se pudo revisar NO mueve el ultimo exito: que el control no llegue a todos tambien se tiene que notar.
 */
@Component
public class ControlDiarioDeLasCadenas {

    static final String METRICA = "aportaya.transparencia.control_de_cadenas";

    private static final Logger BITACORA = LoggerFactory.getLogger(ControlDiarioDeLasCadenas.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-0000-0000-000000000073");

    private final Datos datos;
    private final TransaccionAparte transaccion;
    private final CadenaRepositorio cadenas;
    private final CU73VerificarCadena cu73;
    private final Reloj reloj;
    /** Sin corridas buenas todavia: NaN, que no es «hace mucho» ni «recien». */
    private final AtomicReference<Double> ultimoExito = new AtomicReference<>(Double.NaN);

    public ControlDiarioDeLasCadenas(
            Datos datos,
            TransaccionAparte transaccion,
            CadenaRepositorio cadenas,
            CU73VerificarCadena cu73,
            Reloj reloj,
            MeterRegistry metricas) {
        this.datos = datos;
        this.transaccion = transaccion;
        this.cadenas = cadenas;
        this.cu73 = cu73;
        this.reloj = reloj;
        Gauge.builder(METRICA + ".ultimo_exito_epoch_segundos", ultimoExito, AtomicReference::get)
                .strongReference(true)
                .register(metricas);
    }

    @Scheduled(cron = "${aportaya.transparencia.control-de-cadenas.cron}", zone = "America/La_Paz")
    @SchedulerLock(name = "transparencia-control-de-cadenas", lockAtMostFor = "PT2H", lockAtLeastFor = "PT30S")
    public void correr() {
        var ctx = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        var grupos = transaccion.en(() -> datos.conContexto(ctx, cadenas::gruposConHistoria));
        int rotas = 0;
        int sinRevisar = 0;
        for (UUID grupo : grupos) {
            try {
                if (!cu73.controlar(grupo, ctx)) {
                    rotas++;
                    BITACORA.error("CU-73 · la cadena del grupo {} esta rota", grupo);
                }
            } catch (RuntimeException fallo) {
                sinRevisar++;
                BITACORA.warn(
                        "CU-73 · no se pudo revisar la cadena del grupo {}: {}",
                        grupo,
                        fallo.getClass().getSimpleName());
            }
        }
        if (sinRevisar == 0) {
            ultimoExito.set((double) reloj.ahora().getEpochSecond());
        }
        BITACORA.info(
                "CU-73 · control de cadenas: {} grupos, {} rotas, {} sin revisar", grupos.size(), rotas, sinRevisar);
    }
}
