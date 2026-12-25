package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosConsultados;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.DesembolsoAcreditado;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.DesembolsoDevuelto;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.GrupoIniciado;
import bo.aportaya.notificaciones.aplicacion.AvisosConsultados.SorteoRevelado;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * H1.S4 / D-16 · el borde con Kafka de {@link AvisosConsultados}: {@code grupos.grupo_iniciado},
 * {@code grupos.sorteo_revelado}, {@code entregas.desembolso_acreditado} y {@code entregas.desembolso_devuelto}. Lee SOLO los campos que usa del evento tal
 * como lo emite el productor hoy (sin pedirle campos nuevos: decisión de la orquestadora) y deja el resto a la consulta
 * al dueño. Mal formado ⇒ {@link IllegalArgumentException} (cola muerta sin reintento, B-13).
 *
 * <p>APAGADO por omisión ({@code aportaya.notificaciones.avisos-consultados.habilitado}): los endpoints que consulta
 * todavía no existen en los productores. Al encenderlo, el grupo de consumo nuevo lee desde el principio (R12-14):
 * el corte por antigüedad es D-13 (decisión del dueño de CU-80).
 */
@Component
@ConditionalOnProperty(name = "aportaya.notificaciones.avisos-consultados.habilitado", havingValue = "true")
public class ConsumidorDeHechosConsultadosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeHechosConsultadosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final AvisosConsultados avisos;

    public ConsumidorDeHechosConsultadosKafka(AvisosConsultados avisos) {
        this.avisos = avisos;
    }

    @KafkaListener(topics = "aportaya.grupos.grupo_iniciado", groupId = "${spring.application.name}-avisos-grupo")
    public void alIniciarGrupo(ConsumerRecord<String, String> registro) {
        GrupoIniciado hecho = leerGrupoIniciado(registro);
        var resultado = avisos.alIniciarGrupo(hecho, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        // Identificadores y resultado; nunca datos de personas (regla 90.2.1).
        BITACORA.info("grupo iniciado {} (grupo {}) -> {}", hecho.eventoId(), hecho.grupoId(), resultado);
    }

    @KafkaListener(topics = "aportaya.grupos.sorteo_revelado", groupId = "${spring.application.name}-avisos-sorteo")
    public void alRevelarSorteo(ConsumerRecord<String, String> registro) {
        SorteoRevelado hecho = leerSorteo(registro);
        var resultado = avisos.alRevelarSorteo(hecho, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        BITACORA.info("sorteo revelado {} (grupo {}) -> {}", hecho.eventoId(), hecho.grupoId(), resultado);
    }

    @KafkaListener(
            topics = "aportaya.entregas.desembolso_acreditado",
            groupId = "${spring.application.name}-avisos-desembolso")
    public void alAcreditarDesembolso(ConsumerRecord<String, String> registro) {
        DesembolsoAcreditado hecho = leerDesembolso(registro);
        var resultado = avisos.alAcreditarDesembolso(hecho, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        BITACORA.info("desembolso acreditado {} (entrega {}) -> {}", hecho.eventoId(), hecho.entregaId(), resultado);
    }

    @KafkaListener(
            topics = "aportaya.entregas.desembolso_devuelto",
            groupId = "${spring.application.name}-avisos-devolucion")
    public void alDevolverDesembolso(ConsumerRecord<String, String> registro) {
        DesembolsoDevuelto hecho = leerDevolucion(registro);
        var resultado = avisos.alDevolverDesembolso(hecho, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        BITACORA.info("desembolso devuelto {} (entrega {}) -> {}", hecho.eventoId(), hecho.entregaId(), resultado);
    }

    static GrupoIniciado leerGrupoIniciado(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        JsonNode cupos = cuerpo.get("cupos");
        JsonNode total = cuerpo.get("cuposTotales");
        if (cupos == null || !cupos.isArray() || cupos.isEmpty() || total == null || !total.canConvertToInt()) {
            throw new IllegalArgumentException("El grupo iniciado no trae cupos ni cuposTotales");
        }
        List<UUID> participantes = new ArrayList<>();
        cupos.forEach(c -> participantes.add(uuid(c, "participanteId")));
        if (participantes.size() != total.intValue()) {
            throw new IllegalArgumentException("El grupo iniciado trae otra cantidad de cupos que cuposTotales");
        }
        return new GrupoIniciado(eventoId(registro), uuid(cuerpo, "grupoId"), total.intValue(), participantes);
    }

    static SorteoRevelado leerSorteo(ConsumerRecord<String, String> registro) {
        return new SorteoRevelado(eventoId(registro), uuid(cuerpo(registro), "grupoId"));
    }

    static DesembolsoAcreditado leerDesembolso(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        return new DesembolsoAcreditado(
                eventoId(registro),
                uuid(cuerpo, "entregaId"),
                UUID.nameUUIDFromBytes(texto(cuerpo, "referenciaProveedor").getBytes(StandardCharsets.UTF_8)),
                monto(cuerpo),
                Moneda.valueOf(texto(cuerpo, "moneda")).name());
    }

    static DesembolsoDevuelto leerDevolucion(ConsumerRecord<String, String> registro) {
        JsonNode cuerpo = cuerpo(registro);
        return new DesembolsoDevuelto(
                eventoId(registro),
                uuid(cuerpo, "entregaId"),
                uuid(cuerpo, "ordenId"),
                monto(cuerpo),
                Moneda.valueOf(texto(cuerpo, "moneda")).name(),
                texto(cuerpo, "motivo"));
    }

    private static BigDecimal monto(JsonNode cuerpo) {
        try {
            BigDecimal monto = new BigDecimal(texto(cuerpo, "monto"));
            if (monto.signum() < 0 || monto.scale() > 2) {
                throw new IllegalArgumentException("El importe del desembolso no es un monto valido");
            }
            return monto;
        } catch (ArithmeticException ilegible) {
            throw new IllegalArgumentException("El importe del desembolso no se puede leer", ilegible);
        }
    }

    private static UUID eventoId(ConsumerRecord<String, String> registro) {
        return UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id"));
    }

    private static JsonNode cuerpo(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
            if (cuerpo == null || !cuerpo.isObject()) {
                throw new IllegalArgumentException("El cuerpo del evento no es un objeto");
            }
            return cuerpo;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    private static String texto(JsonNode cuerpo, String campo) {
        if (cuerpo == null
                || !cuerpo.hasNonNull(campo)
                || cuerpo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return cuerpo.get(campo).asText();
    }

    private static UUID uuid(JsonNode cuerpo, String campo) {
        return UUID.fromString(texto(cuerpo, campo));
    }
}
