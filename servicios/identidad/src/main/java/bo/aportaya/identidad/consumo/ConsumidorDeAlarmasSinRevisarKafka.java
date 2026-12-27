package bo.aportaya.identidad.consumo;

import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios;
import bo.aportaya.identidad.aplicacion.AvisarASuperusuarios.Alarma;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Condicion 173 · {@code notificaciones} se dio cuenta de que las alarmas dejaron de revisarse. El evaluador, que es quien pide
 * los avisos, es justo lo que no anda: por eso llega por evento. Sale el mismo correo que por {@link AvisarASuperusuarios}, una
 * vez por {@code event_id}. Un mensaje con otra forma se rechaza con excepcion y no se marca como consumido.
 */
@Component
@ConditionalOnProperty(
        name = "aportaya.identidad.aviso-superusuarios.por-evento",
        havingValue = "true",
        matchIfMissing = true)
public class ConsumidorDeAlarmasSinRevisarKafka {

    static final String TEMA = "aportaya.notificaciones.alarmas_sin_revisar";
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000174");
    private static final Set<String> SITUACIONES = Set.of("DISPARADA", "SIGUE", "RESUELTA");
    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAlarmasSinRevisarKafka.class);

    private final AvisarASuperusuarios avisos;

    public ConsumidorDeAlarmasSinRevisarKafka(AvisarASuperusuarios avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(topics = TEMA, groupId = "${spring.application.name}-alarmas-sin-revisar")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        var sobre = SobreDeEvento.de(registro);
        int personas = avisos.avisarPorEvento(
                sobre.eventoId(),
                List.of(leer(sobre)),
                ContextoSesion.deSistema(
                        PROCESO, new Traza(sobre.correlationId().toString())));
        if (personas == 0) {
            BITACORA.warn("alarmas sin revisar (evento {}): no hay ningun superusuario activo", sobre.eventoId());
        }
    }

    static Alarma leer(SobreDeEvento sobre) {
        String codigo = sobre.texto("codigo");
        String situacion = sobre.texto("situacion");
        if (!codigo.matches("ALR-[0-9]{1,4}") || !SITUACIONES.contains(situacion)) {
            throw new IllegalArgumentException("codigo o situacion de alarma desconocidos");
        }
        return new Alarma(codigo, situacion, false);
    }
}
