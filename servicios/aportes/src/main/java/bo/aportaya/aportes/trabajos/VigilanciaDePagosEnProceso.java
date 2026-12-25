package bo.aportaya.aportes.trabajos;

import bo.aportaya.aportes.infraestructura.PagoEnProcesoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Un pago con saldo se confirma en segundos. Si alguno lleva mas de {@link #DEMASIADO}, {@code nucleo-financiero} esta caido
 * o su respuesta quedo en la cola muerta: la persona no puede pagar esa cuota y hay que mirarlo
 * ({@code docs/operacion/pago-en-proceso-trabado.md}). Solo cuenta y avisa: no resuelve ningun pago por su cuenta, porque
 * no sabe si la plata salio.
 */
@Component
@ConditionalOnProperty(name = "aportaya.aportes.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class VigilanciaDePagosEnProceso {

    public static final String METRICA = "aportes.pagos_en_proceso_trabados";
    static final Duration DEMASIADO = Duration.ofMinutes(10);

    private static final Logger LOG = LoggerFactory.getLogger(VigilanciaDePagosEnProceso.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000032");

    private final Datos datos;
    private final TransactionTemplate lectura;
    private final PagoEnProcesoRepositorio pagos;
    private final Reloj reloj;
    private final AtomicInteger trabados = new AtomicInteger();

    public VigilanciaDePagosEnProceso(
            Datos datos,
            PlatformTransactionManager transacciones,
            PagoEnProcesoRepositorio pagos,
            Reloj reloj,
            MeterRegistry metricas) {
        this.datos = datos;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.pagos = pagos;
        this.reloj = reloj;
        Gauge.builder(METRICA, trabados, AtomicInteger::get)
                .description("Pagos con saldo que llevan mas de diez minutos sin confirmarse")
                .register(metricas);
    }

    @Scheduled(cron = "${aportaya.aportes.trabajos.pagos-en-proceso.cron:0 */5 * * * *}", zone = "America/La_Paz")
    public void contar() {
        try {
            var ctx = ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString()));
            var limite = reloj.ahora().minus(DEMASIADO).atOffset(ZoneOffset.UTC);
            int cuantos = lectura.execute(t -> datos.conContexto(ctx, dsl -> pagos.esperandoDesdeAntesDe(dsl, limite)));
            trabados.set(cuantos);
            if (cuantos > 0) {
                LOG.warn("CU-21 · {} pago(s) con saldo llevan mas de {} sin confirmarse", cuantos, DEMASIADO);
            }
        } catch (RuntimeException fallo) {
            LOG.warn(
                    "CU-21 · no se pudo contar los pagos en proceso: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
