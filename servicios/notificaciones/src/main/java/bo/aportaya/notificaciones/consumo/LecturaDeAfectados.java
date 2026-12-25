package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Novedad;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/**
 * CU-55 · a esta persona la alcanzo un incidente de seguridad ({@code cumplimiento-notificaciones-titular-afectado.json}). El
 * aviso no dice que paso, como ni a cuantos: eso ayuda a quien ataco. Sin persona se RECHAZA: callarse la deja sin enterarse.
 */
final class LecturaDeAfectados {

    static final String AVISO = "INCIDENTE_CON_TUS_DATOS";

    private LecturaDeAfectados() {}

    static Novedad leer(ConsumerRecord<String, String> registro) {
        JsonNode c = LecturaDeMovimientos.cuerpo(registro);
        return new Novedad(
                UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id")),
                UUID.fromString(registro.key()),
                LecturaDeMovimientos.uuid(c, "usuarioId"),
                AVISO,
                AVISO,
                Map.of(
                        "fecha", VariablesDelAviso.fechaYHora(LecturaDeMovimientos.ocurridoEn(registro)),
                        "codigo", LecturaDeMovimientos.texto(c, "codigo")),
                OptionalInt.empty(),
                null,
                null,
                null);
    }
}
