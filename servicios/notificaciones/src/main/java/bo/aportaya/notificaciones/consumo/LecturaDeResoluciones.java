package bo.aportaya.notificaciones.consumo;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Aviso;
import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Movimiento;
import bo.aportaya.notificaciones.dominio.VariablesDelAviso;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.DateTimeException;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;

/**
 * Lo que se resolvio sobre una persona: su reclamo, su sancion como organizador, un expediente sobre su cuenta. El aviso dice que
 * paso y como seguir; nunca el motivo que escribio un analista, que puede nombrar a otra persona (regla 90.2).
 *
 * <p>Los hechos de la UIF, los casos y las alertas de cumplimiento NO pasan por aca: avisarlos esta prohibido.
 */
final class LecturaDeResoluciones {

    static final String RECLAMO_RESPONDIDO = "aportaya.cumplimiento.reclamo_respondido";
    static final String RECLAMO_PRORROGADO = "aportaya.cumplimiento.reclamo_prorrogado";
    static final String INSTANCIA_RESUELTA = "aportaya.cumplimiento.instancia_resuelta";
    static final String DILIGENCIA_OBSERVADA = "aportaya.cumplimiento.diligencia_observada";
    static final String RESTRINGIDO = "aportaya.garantia.usuario_restringido";
    static final String RESTRICCION_LEVANTADA = "aportaya.garantia.restriccion_levantada";
    static final String SANCIONADO = "aportaya.organizador.sancionado";
    static final String APELACION_RESUELTA = "aportaya.organizador.apelacion_resuelta";
    static final String MEDIDA_PROPUESTA = "aportaya.identidad.medida_cuenta_propuesta";
    static final String MEDIDA_DECIDIDA = "aportaya.identidad.medida_cuenta_decidida";
    static final String MEDIDA_REVOCADA = "aportaya.identidad.medida_cuenta_revocada";
    static final String MEDIDA_FIRME = "aportaya.identidad.medida_cuenta_firme";
    static final String ENTREGA_LIBERADA = "aportaya.identidad.medida_cuenta_entrega_liberada";

    private static final Map<String, String> RESPUESTAS = Map.of(
            "FAVORABLE", "te dimos la razón",
            "PARCIAL", "te dimos la razón en parte",
            "DESFAVORABLE", "no te dimos la razón",
            "DESISTIDO", "quedó cerrado porque lo retiraste");
    private static final Map<String, String> SANCIONES = Map.of(
            "ADVERTENCIA", "una advertencia",
            "REDUCCION_LIMITE", "una reducción de tus límites",
            "SUSPENSION", "una suspensión",
            "INHABILITACION", "una inhabilitación");

    private LecturaDeResoluciones() {}

    static Movimiento leer(ConsumerRecord<String, String> registro) {
        JsonNode c = LecturaDeMovimientos.cuerpo(registro);
        return new Movimiento(
                UUID.fromString(ConsumidorDeAvisosDelCicloKafka.cabecera(registro, "event_id")),
                UUID.fromString(registro.key()),
                LecturaDeMovimientos.ocurridoEn(registro),
                c.hasNonNull("usuarioId")
                        ? avisos(registro, c)
                        : List.of()); // anterior al pacto: no dice de quien es y no se adivina
    }

    private static List<Aviso> avisos(ConsumerRecord<String, String> registro, JsonNode c) {
        return switch (registro.topic()) {
            case RECLAMO_RESPONDIDO ->
                uno(
                        registro,
                        c,
                        "RECLAMO_RESUELTO",
                        Map.of("codigo", codigo(c), "resultado", conocido(RESPUESTAS, c, "resultado")));
            case RECLAMO_PRORROGADO ->
                uno(
                        registro,
                        c,
                        "RECLAMO_PRORROGADO",
                        Map.of("codigo", codigo(c), "fecha_limite", fecha(c, "prorrogaHasta")));
            case INSTANCIA_RESUELTA -> uno(registro, c, "RECLAMO_INSTANCIA_RESUELTA", Map.of("codigo", codigo(c)));
            case DILIGENCIA_OBSERVADA -> uno(registro, c, "DOCUMENTOS_FALTANTES", Map.of());
            case RESTRINGIDO -> restringida(registro, c);
            case RESTRICCION_LEVANTADA -> uno(registro, c, "RESTRICCION_POR_DEUDA_LEVANTADA", Map.of());
            case SANCIONADO ->
                uno(
                        registro,
                        c,
                        "SANCION_NOTIFICADA",
                        Map.of(
                                "sancion",
                                conocido(SANCIONES, c, "tipo"),
                                "fecha_limite",
                                fecha(c, "puedeApelarHasta")));
            case APELACION_RESUELTA ->
                switch (LecturaDeMovimientos.texto(c, "estadoDeLaSancion")) {
                    case "REVOCADA" -> uno(registro, c, "SANCION_REVOCADA", Map.of());
                    case "VIGENTE" -> uno(registro, c, "SANCION_CONFIRMADA", Map.of());
                    default -> throw new IllegalArgumentException("estadoDeLaSancion fuera del pacto");
                };
            case MEDIDA_PROPUESTA -> uno(registro, c, "MEDIDA_DE_CUENTA_ABIERTA", Map.of());
            case MEDIDA_DECIDIDA -> decidida(registro, c);
            case MEDIDA_REVOCADA -> uno(registro, c, "MEDIDA_DE_CUENTA_SIN_EFECTO", Map.of());
            case MEDIDA_FIRME -> uno(registro, c, "MEDIDA_DE_CUENTA_FIRME", Map.of());
            case ENTREGA_LIBERADA -> uno(registro, c, "ENTREGA_LIBERADA", Map.of());
            default -> throw new IllegalArgumentException("Topico sin aviso: " + registro.topic());
        };
    }

    /**
     * Uno anterior al pacto trae a la persona y no {@code restriccionId}: su levantamiento no dice de quien era, asi que se le
     * avisaria una restriccion que quiza ya no tiene. No se avisa.
     */
    private static List<Aviso> restringida(ConsumerRecord<String, String> registro, JsonNode c) {
        if (!c.hasNonNull("restriccionId")) {
            return List.of();
        }
        String hasta = LecturaDeMovimientos.texto(c, "vigenteHasta");
        return uno(
                registro,
                c,
                "RESTRICCION_POR_DEUDA",
                Map.of(
                        "vigencia",
                        "INDEFINIDA".equals(hasta)
                                ? "por ahora, sin fecha de fin"
                                : "hasta el " + fecha(c, "vigenteHasta")));
    }

    private static List<Aviso> decidida(ConsumerRecord<String, String> registro, JsonNode c) {
        return switch (c.path("resultado").asText("")) {
            case "CONFIRMADA" -> uno(registro, c, "MEDIDA_DE_CUENTA_CONFIRMADA", Map.of());
            case "DESESTIMADA" -> uno(registro, c, "MEDIDA_DE_CUENTA_SIN_EFECTO", Map.of());
            case "" -> List.of(); // anterior al pacto: no se sabe que se decidio
            default -> throw new IllegalArgumentException("resultado fuera del pacto");
        };
    }

    private static List<Aviso> uno(
            ConsumerRecord<String, String> registro, JsonNode c, String tipo, Map<String, String> datos) {
        Map<String, String> variables = new HashMap<>(datos);
        variables.put("fecha", VariablesDelAviso.fechaYHora(LecturaDeMovimientos.ocurridoEn(registro)));
        return List.of(new Aviso(tipo, LecturaDeMovimientos.uuid(c, "usuarioId"), variables));
    }

    private static String codigo(JsonNode c) {
        return LecturaDeMovimientos.texto(c, "codigo");
    }

    private static String conocido(Map<String, String> textos, JsonNode c, String campo) {
        String dicho = textos.get(LecturaDeMovimientos.texto(c, campo));
        if (dicho == null) {
            throw new IllegalArgumentException(campo + " fuera del pacto");
        }
        return dicho;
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
