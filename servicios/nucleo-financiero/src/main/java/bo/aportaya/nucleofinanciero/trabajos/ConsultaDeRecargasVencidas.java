package bo.aportaya.nucleofinanciero.trabajos;

import bo.aportaya.nucleofinanciero.aplicacion.CU10ConsultarRecargasVencidas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Dispara {@link CU10ConsultarRecargasVencidas}: que dos replicas no pregunten por la misma lo resuelve la base. */
@Component
public class ConsultaDeRecargasVencidas {

    private static final Logger LOG = LoggerFactory.getLogger(ConsultaDeRecargasVencidas.class);

    /** El identificador de proceso del actor Sistema; no es una persona ni una fila de usuario. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000016");

    private final CU10ConsultarRecargasVencidas consulta;
    private final int maximoPorCorrida;

    public ConsultaDeRecargasVencidas(
            CU10ConsultarRecargasVencidas consulta,
            @Value("${aportaya.recarga.vencidas.maximo-por-corrida}") int maximoPorCorrida) {
        this.consulta = consulta;
        this.maximoPorCorrida = maximoPorCorrida;
    }

    @Scheduled(cron = "${aportaya.recarga.vencidas.cron}", zone = "America/La_Paz")
    public void correr() {
        var sistema =
                ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        try {
            var corrida = consulta.consultar(sistema, maximoPorCorrida);
            if (corrida.acreditadas() > 0) {
                LOG.info(
                        "CU-174 · recargas vencidas: {} consultada(s), {} acreditada(s)",
                        corrida.consultadas(),
                        corrida.acreditadas());
            }
        } catch (RuntimeException fallo) {
            LOG.error(
                    "CU-174 · la corrida de recargas vencidas fallo: {}",
                    fallo.getClass().getSimpleName());
        }
    }
}
