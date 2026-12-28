package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisoDeExpedienteAnulado.Anulacion;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/**
 * De {@code garantia.atraso_desestimado} ({@code garantia-notificaciones-atraso-desestimado}) a la anulacion que se avisa.
 * Vacio con un descargo o una apelacion aceptados: esos ya tienen su aviso. Lo que no se entiende se rechaza.
 */
final class LecturaDeAnulaciones {

    private LecturaDeAnulaciones() {}

    static Optional<Anulacion> leer(ConsumerRecord<String, String> registro) {
        JsonNode c = LecturaDeMovimientos.cuerpo(registro);
        return switch (LecturaDeMovimientos.texto(c, "origen")) {
            case "ANULACION" ->
                Optional.of(new Anulacion(
                        UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id")),
                        LecturaDeMovimientos.uuid(c, "expedienteId"),
                        LecturaDeMovimientos.uuid(c, "usuarioId"),
                        LecturaDeMovimientos.ocurridoEn(registro)));
            case "DESCARGO", "APELACION" -> Optional.empty();
            default -> throw new IllegalArgumentException("origen desconocido");
        };
    }
}
