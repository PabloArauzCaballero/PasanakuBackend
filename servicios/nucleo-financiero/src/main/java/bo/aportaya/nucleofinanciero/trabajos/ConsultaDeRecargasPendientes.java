package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.CU10ConsultarRecargasPendientes;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * H3.S2.M1 · cada pocos segundos le pregunta al banco por las recargas pendientes y acredita las que pago (U2).
 *
 * <p>Solo dispara {@link CU10ConsultarRecargasPendientes#consultar}; la exclusion entre replicas la da
 * {@code FOR UPDATE SKIP LOCKED} sobre la fila de cada orden, no un candado del trabajo. La cadencia (A1) es
 * {@code aportaya.recarga.consulta.cadencia-ms} (10 s por defecto).
 */
@Component
public class ConsultaDeRecargasPendientes {

    private static final Logger LOG = LoggerFactory.getLogger(ConsultaDeRecargasPendientes.class);

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000013");

    private final CU10ConsultarRecargasPendientes consulta;
    private final int maximoPorCorrida;

    public ConsultaDeRecargasPendientes(
            CU10ConsultarRecargasPendientes consulta,
            @Value("${aportaya.recarga.consulta.maximo-por-corrida:50}") int maximoPorCorrida) {
        this.consulta = consulta;
        this.maximoPorCorrida = maximoPorCorrida;
    }

    @Scheduled(
            fixedDelayString = "${aportaya.recarga.consulta.cadencia-ms:10000}",
            initialDelayString = "${aportaya.recarga.consulta.cadencia-ms:10000}")
    public void correr() {
        ContextoSesion sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        try {
            var corrida = consulta.consultar(sistema, maximoPorCorrida);
            if (corrida.acreditadas() > 0 || corrida.fallidas() > 0) {
                LOG.info(
                        "CU-10 consulta automatica · {} consultada(s), {} acreditada(s), {} sin cambio, {} fallida(s)",
                        corrida.consultadas(),
                        corrida.acreditadas(),
                        corrida.sinCambio(),
                        corrida.fallidas());
            }
        } catch (RuntimeException fallo) {
            LOG.error(
                    "CU-10 consulta automatica · la corrida fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
