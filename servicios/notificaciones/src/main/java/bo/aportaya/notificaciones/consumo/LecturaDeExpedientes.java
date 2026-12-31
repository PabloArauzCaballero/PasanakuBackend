package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Novedad;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/**
 * De un evento de {@code garantia} a la novedad que se le avisa a la persona ({@code garantia-notificaciones-*}). Puro. Sin
 * persona o sin plazo se RECHAZA: callarse dejaria a alguien sin enterarse de que puede defenderse.
 */
final class LecturaDeExpedientes {

    static final String DECLARADO = "aportaya.garantia.incumplimiento_declarado";
    static final String POR_VENCER = "aportaya.garantia.descargo_por_vencer";
    static final String DESCARGO_RESUELTO = "aportaya.garantia.descargo_resuelto";
    static final String FIRME = "aportaya.garantia.expediente_firme";
    static final String APELACION_RESUELTA = "aportaya.garantia.apelacion_resuelta";

    /** CU-245: se le va a cobrar plata que recibio de un pago anulado. Mismo plazo que el descargo de la mora. */
    static final String RESTITUCION = "aportaya.nucleo_financiero.restitucion_por_avisar";

    private LecturaDeExpedientes() {}

    static Novedad leer(ConsumerRecord<String, String> registro) {
        JsonNode c = LecturaDeMovimientos.cuerpo(registro);
        return switch (registro.topic()) {
            case DECLARADO ->
                novedad(
                        registro,
                        c,
                        "DESCARGO_HABILITADO",
                        "DESCARGO_HABILITADO",
                        dias(c, "diasHabilesDeDescargo"),
                        null);
            case POR_VENCER ->
                novedad(registro, c, "DESCARGO_POR_VENCER", "DESCARGO_POR_VENCER", OptionalInt.empty(), limite(c));
            case DESCARGO_RESUELTO ->
                booleano(c, "aceptado")
                        ? novedad(registro, c, "DESCARGO_ACEPTADO", "DESCARGO_RESUELTO", OptionalInt.empty(), null)
                        : novedad(
                                registro,
                                c,
                                "DESCARGO_RECHAZADO",
                                "DESCARGO_RESUELTO",
                                dias(c, "diasHabilesDeApelacion"),
                                null);
            case FIRME -> novedad(registro, c, "EXPEDIENTE_FIRME", "EXPEDIENTE_FIRME", OptionalInt.empty(), null);
            case APELACION_RESUELTA ->
                novedad(
                        registro,
                        c,
                        booleano(c, "aceptada") ? "APELACION_ACEPTADA" : "APELACION_RECHAZADA",
                        "APELACION_RESUELTA",
                        OptionalInt.empty(),
                        null);
            case RESTITUCION -> restitucion(registro, c);
            default -> throw new IllegalArgumentException("Topico sin aviso: " + registro.topic());
        };
    }

    private static Novedad restitucion(ConsumerRecord<String, String> registro, JsonNode c) {
        Moneda moneda = Moneda.valueOf(LecturaDeMovimientos.texto(c, "moneda"));
        BigDecimal monto = new BigDecimal(LecturaDeMovimientos.texto(c, "monto"));
        if (monto.signum() <= 0 || monto.scale() > 2) {
            throw new IllegalArgumentException("El importe del evento no es un monto valido");
        }
        // A quien representa a un negocio se le dice que el cobro es del negocio, no suyo.
        String tipo = booleano(c, "delNegocio") ? "RESTITUCION_DE_NEGOCIO_HABILITADA" : "RESTITUCION_HABILITADA";
        return new Novedad(
                UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id")),
                LecturaDeMovimientos.uuid(c, "referenciaId"),
                LecturaDeMovimientos.uuid(c, "usuarioId"),
                tipo,
                tipo,
                Map.of("monto", VariablesDelAviso.importe(monto, moneda.name())),
                dias(c, "diasHabilesDeDescargo"),
                null,
                null,
                null);
    }

    private static Novedad novedad(
            ConsumerRecord<String, String> registro,
            JsonNode c,
            String aviso,
            String constancia,
            OptionalInt diasHabiles,
            Instant limite) {
        Map<String, String> variables = new HashMap<>();
        variables.put("fecha", VariablesDelAviso.fechaYHora(LecturaDeMovimientos.ocurridoEn(registro)));
        variables.put("codigo", LecturaDeMovimientos.texto(c, "codigoExpediente"));
        if (DECLARADO.equals(registro.topic())) {
            variables.put("asunto", asunto(c));
        }
        return new Novedad(
                UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id")),
                LecturaDeMovimientos.uuid(c, "expedienteId"),
                LecturaDeMovimientos.uuid(c, "usuarioId"),
                aviso,
                constancia,
                variables,
                diasHabiles,
                limite,
                // Aditivo: un evento anterior no lo trae y se avisa una vez por expediente, como hasta ahora.
                FIRME.equals(registro.topic()) && c.hasNonNull("fechaLimite") ? limite(c) : null,
                "ACCESO_RECUPERADO".equals(c.path("motivoDelAviso").asText()) ? instante(c, "accesoDesde") : null);
    }

    /** El motivo dicho sin culpar y con su monto. Lo que no se conoce se dice en general: nunca el codigo interno. */
    private static String asunto(JsonNode c) {
        String moneda = Moneda.valueOf(LecturaDeMovimientos.texto(c, "moneda")).name();
        BigDecimal monto = new BigDecimal(LecturaDeMovimientos.texto(c, "monto"));
        if (monto.signum() < 0 || monto.scale() > 2) {
            throw new IllegalArgumentException("El importe del evento no es un monto valido");
        }
        String importe = VariablesDelAviso.importe(monto, moneda);
        return switch (LecturaDeMovimientos.texto(c, "tipo")) {
            case "APORTE_IMPAGO", "APORTE_ATRASADO" -> "una cuota de " + importe + " que no figura pagada";
            case "APORTE_PARCIAL" -> "una cuota pagada en parte, con " + importe + " pendientes";
            case "PAGO_RECHAZADO_O_REVERSADO" -> "un pago de " + importe + " que no se pudo acreditar";
            case "INCUMPLIMIENTO_PLAN_REGULARIZACION" -> "un plan de pagos con " + importe + " pendientes";
            default ->
                "un hecho en tu pasanaku que tenemos que revisar" + (monto.signum() == 0 ? "" : ", por " + importe);
        };
    }

    private static OptionalInt dias(JsonNode c, String campo) {
        int dias = Integer.parseInt(LecturaDeMovimientos.texto(c, campo)); // NumberFormatException es IllegalArgument
        if (dias < 1) {
            throw new IllegalArgumentException(campo + " tiene que ser mayor que cero");
        }
        return OptionalInt.of(dias);
    }

    private static Instant limite(JsonNode c) {
        return instante(c, "fechaLimite");
    }

    static Instant instante(JsonNode c, String campo) {
        try {
            return Instant.parse(LecturaDeMovimientos.texto(c, campo));
        } catch (DateTimeParseException ilegible) {
            throw new IllegalArgumentException(campo + " no se puede leer", ilegible);
        }
    }

    static boolean booleano(JsonNode c, String campo) {
        return switch (LecturaDeMovimientos.texto(c, campo)) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException(campo + " no es verdadero ni falso");
        };
    }
}
