package bo.aportaya.publicidad.trabajos;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes;
import bo.aportaya.publicidad.aplicacion.ConsultarLiquidacionesPendientes.Pendiente;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import java.util.UUID;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * CU-114 · el control diario de que todo lo consumido este facturado o pendiente. No corrige nada: avisa.
 *
 * <p>Metrica {@code aportaya.publicidad.liquidacion.control}, etiqueta {@code hallazgo}: {@code sin_liquidar} (un mes terminado
 * que nadie liquido), {@code consumo_posterior} (entra en la proxima factura), {@code facturado_de_mas},
 * {@code campana_descuadrada} y {@code otra_moneda} (los tres piden que alguien mire), {@code correccion_sin_confirmar} (aprobada hace mas de las horas
 * configuradas sin que {@code erp} confirme: ese consumo no se factura) y {@code fallos} si no pudo correr.
 */
@Component
@ConditionalOnProperty(name = "aportaya.publicidad.trabajos.habilitados", havingValue = "true", matchIfMissing = true)
public class ControlDiarioDeLiquidaciones {

    static final String METRICA = "aportaya.publicidad.liquidacion.control";

    private static final Logger LOG = LoggerFactory.getLogger(ControlDiarioDeLiquidaciones.class);
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000a1b");

    private final ConsultarLiquidacionesPendientes consulta;
    private final MeterRegistry metricas;

    private final int horasSinConfirmar;

    public ControlDiarioDeLiquidaciones(
            ConsultarLiquidacionesPendientes consulta,
            MeterRegistry metricas,
            @Value("${aportaya.publicidad.trabajos.control-liquidaciones.horas-sin-confirmar:24}")
                    int horasSinConfirmar) {
        this.horasSinConfirmar = horasSinConfirmar;
        this.consulta = consulta;
        this.metricas = metricas;
    }

    @Scheduled(
            cron = "${aportaya.publicidad.trabajos.control-liquidaciones.cron:0 20 4 * * *}",
            zone = "America/La_Paz")
    @SchedulerLock(name = "publicidad-control-liquidaciones", lockAtMostFor = "PT30M", lockAtLeastFor = "PT30S")
    public void correr() {
        try {
            var proceso = ContextoSesion.deSistema(
                    PROCESO, new Traza(UUID.randomUUID().toString()));
            var control = consulta.controlar(proceso);
            avisar("sin_liquidar", enTexto(control.sinLiquidar()));
            avisar("consumo_posterior", enTexto(control.consumoPosterior()));
            avisar("facturado_de_mas", enTexto(control.facturadoDeMas()));
            avisar("campana_descuadrada", control.campanasDescuadradas());
            avisar("otra_moneda", control.campanasEnOtraMoneda());
            avisar("correccion_sin_confirmar", consulta.correccionesSinConfirmar(horasSinConfirmar, proceso));
        } catch (RuntimeException fallo) {
            metricas.counter(METRICA, "hallazgo", "fallos").increment();
            LOG.warn(
                    "CU-114 · el control de liquidaciones fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }

    /** Solo identificadores y meses: ni importes ni nombres (regla 90.2.1). */
    private static List<String> enTexto(List<Pendiente> pendientes) {
        return pendientes.stream().map(p -> p.cuentaId() + "/" + p.mes()).toList();
    }

    private void avisar(String hallazgo, List<?> ids) {
        if (!ids.isEmpty()) {
            metricas.counter(METRICA, "hallazgo", hallazgo).increment(ids.size());
            LOG.warn(
                    "CU-114 · control de liquidaciones: {}={} primeros={}",
                    hallazgo,
                    ids.size(),
                    ids.stream().limit(10).toList());
        }
    }
}
