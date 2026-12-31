package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.notificaciones.dominio.puertos.DeQuienEsElReclamo;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/**
 * Lo que se resolvio sobre un reclamo. El aviso dice que paso y donde leerlo; nunca la respuesta ni lo que escribio la
 * persona, que pueden nombrar a otra (regla 90.2). Primero se valida el evento y recien despues se pregunta de quien es.
 */
final class LecturaDeReclamos {

    static final String RESPONDIDO = "aportaya.cumplimiento.reclamo_respondido";
    static final String PRORROGADO = "aportaya.cumplimiento.reclamo_prorrogado";
    static final String INSTANCIA_RESUELTA = "aportaya.cumplimiento.instancia_resuelta";

    private static final Map<String, String> RESPUESTAS = Map.of(
            "FAVORABLE", "te dimos la razón",
            "PARCIAL", "te dimos la razón en parte",
            "DESFAVORABLE", "no te dimos la razón",
            "DESISTIDO", "quedó cerrado porque lo retiraste");

    private LecturaDeReclamos() {}

    static Movimiento leer(ConsumerRecord<String, String> registro, DeQuienEsElReclamo dueno) {
        JsonNode c = LecturaDeMovimientos.cuerpo(registro);
        UUID evento = UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id"));
        UUID correlacion = UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "correlation_id"));
        UUID agregado = UUID.fromString(registro.key());
        String tipo;
        Map<String, String> variables = new HashMap<>();
        switch (registro.topic()) {
            case RESPONDIDO -> {
                tipo = "RECLAMO_RESUELTO";
                String dicho = RESPUESTAS.get(LecturaDeMovimientos.texto(c, "resultado"));
                if (dicho == null) {
                    throw new IllegalArgumentException("resultado fuera del pacto");
                }
                variables.put("resultado", dicho);
            }
            case PRORROGADO -> {
                tipo = "RECLAMO_PRORROGADO";
                variables.put("fecha_limite", fecha(c, "prorrogaHasta"));
            }
            case INSTANCIA_RESUELTA -> tipo = "RECLAMO_INSTANCIA_RESUELTA";
            default -> throw new IllegalArgumentException("Topico sin aviso: " + registro.topic());
        }
        var reclamante = dueno.de(agregado, INSTANCIA_RESUELTA.equals(registro.topic()), correlacion);
        variables.put("codigo", reclamante.codigo());
        variables.put("fecha", VariablesDelAviso.fechaYHora(LecturaDeMovimientos.ocurridoEn(registro)));
        return new Movimiento(
                evento,
                agregado,
                LecturaDeMovimientos.ocurridoEn(registro),
                List.of(new Aviso(tipo, reclamante.usuarioId(), variables)),
                false);
    }

    private static String fecha(JsonNode c, String campo) {
        try {
            return VariablesDelAviso.fechaYHora(
                    OffsetDateTime.parse(LecturaDeMovimientos.texto(c, campo)).toInstant());
        } catch (DateTimeException ilegible) {
            throw new IllegalArgumentException(campo + " no se puede leer", ilegible);
        }
    }
}
