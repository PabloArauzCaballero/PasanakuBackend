package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Novedad;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/**
 * CU-55 · a esta persona la alcanzo un incidente de seguridad ({@code cumplimiento-notificaciones-titular-afectado.json}). El
 * aviso dice que tipo de datos suyos se alcanzaron, desde cuando y que puede hacer; nunca el valor, la causa ni a cuantos mas. Sin
 * persona o con un tipo desconocido se RECHAZA: callarse la deja sin enterarse.
 */
final class LecturaDeAfectados {

    static final String AVISO = "INCIDENTE_CON_TUS_DATOS";

    /** Los tipos del contrato de {@code cumplimiento}, en el orden en que se dicen. */
    private static final Map<String, String> TIPOS = new LinkedHashMap<>();

    static {
        TIPOS.put("NOMBRE", "nombre");
        TIPOS.put("CONTACTO", "contacto");
        TIPOS.put("DOCUMENTO", "documento");
        TIPOS.put("FOTOS", "fotos de verificación");
        TIPOS.put("CUENTA_BANCARIA", "cuenta bancaria");
        TIPOS.put("MOVIMIENTOS", "movimientos");
        TIPOS.put("CONTRASENA", "contraseña");
    }

    private LecturaDeAfectados() {}

    static Novedad leer(ConsumerRecord<String, String> registro) {
        JsonNode c = LecturaDeMovimientos.cuerpo(registro);
        return new Novedad(
                UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id")),
                UUID.fromString(registro.key()),
                LecturaDeMovimientos.uuid(c, "usuarioId"),
                AVISO,
                AVISO,
                variables(registro, c),
                OptionalInt.empty(),
                null,
                null,
                null);
    }

    private static Map<String, String> variables(ConsumerRecord<String, String> registro, JsonNode c) {
        List<String> tipos = List.of(LecturaDeMovimientos.texto(c, "datos").split(","));
        if (!TIPOS.keySet().containsAll(tipos)) {
            throw new IllegalArgumentException("datos fuera del pacto");
        }
        List<String> dichos = TIPOS.entrySet().stream()
                .filter(t -> tipos.contains(t.getKey()))
                .map(Map.Entry::getValue)
                .toList();
        String ultimo = dichos.get(dichos.size() - 1);
        return Map.of(
                "fecha",
                VariablesDelAviso.fechaYHora(LecturaDeMovimientos.ocurridoEn(registro)),
                "codigo",
                LecturaDeMovimientos.texto(c, "codigo"),
                "datos",
                dichos.size() == 1 ? ultimo : String.join(", ", dichos.subList(0, dichos.size() - 1)) + " y " + ultimo,
                "desde",
                desde(c.path("desde").asText("")),
                "que_hacer",
                tipos.contains("CONTRASENA")
                        ? "Cambiá tu contraseña y desconfiá de quien te pida códigos."
                        : "Desconfiá de quien te llame o escriba pidiendo códigos o claves.");
    }

    private static String desde(String dia) {
        try {
            return dia.isEmpty()
                    ? "no sabemos desde cuándo"
                    : "desde el " + VariablesDelAviso.fecha(LocalDate.parse(dia));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException("desde no se puede leer", ilegible);
        }
    }
}
