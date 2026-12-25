package bo.aportaya.erp.consumo;

import bo.aportaya.erp.aplicacion.EnlazarAsiento;
import bo.aportaya.erp.aplicacion.EnlazarAsiento.AsientoRegistrado;
import bo.aportaya.erp.dominio.HechoContable;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link EnlazarAsiento}. El libro avisa por estos temas los asientos y los contra-asientos de TODOS los
 * servicios: los que no
 * son de un documento del ERP se dejan pasar. Uno del ERP mal formado se RECHAZA (cola muerta): saltearlo dejaria un
 * documento «sin asiento» que si lo tiene.
 */
@Component
public class ConsumidorDeAsientosRegistradosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAsientosRegistradosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    /** El proceso del sistema que escribe los enlaces. */
    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000e14");

    static final String REVERSOS = "aportaya.nucleo_financiero.asiento_reversado";
    private static final UUID SIN_ORIGEN = new UUID(0, 0);

    private final EnlazarAsiento enlazar;

    public ConsumidorDeAsientosRegistradosKafka(EnlazarAsiento enlazar) {
        this.enlazar = enlazar;
    }

    @KafkaListener(
            topics = {"aportaya.nucleo_financiero.asiento_registrado", ConsumidorDeAsientosRegistradosKafka.REVERSOS},
            groupId = "${spring.application.name}-asientos-registrados")
    public void alRegistrar(ConsumerRecord<String, String> registro) {
        AsientoRegistrado aviso = leer(registro);
        var traza =
                new Traza(UUID.fromString(cabecera(registro, "correlation_id")).toString());
        var resultado = enlazar.enlazar(aviso, ContextoSesion.deSistema(PROCESO, traza));
        if (resultado != EnlazarAsiento.Resultado.DE_OTRO_SERVICIO) {
            BITACORA.info("asiento {} de {} -> {}", aviso.asientoId(), aviso.origenId(), resultado);
        }
    }

    static AsientoRegistrado leer(ConsumerRecord<String, String> registro) {
        try {
            JsonNode cuerpo = registro.value() == null ? null : JSON.readTree(registro.value());
            if (cuerpo == null) {
                throw new IllegalArgumentException("El evento no trae cuerpo");
            }
            boolean reverso = REVERSOS.equals(registro.topic());
            // Un reverso de antes no dice su origen: no se puede enlazar. Si era del ERP, el control diario lo cuenta y
            // lo pide.
            String origenTipo = reverso ? cuerpo.path("origenTipo").asText("") : texto(cuerpo, "origenTipo");
            // El libro no manda el hecho: sale del origen, que en el ERP tiene uno solo. Vacio en los de otro servicio.
            String hecho = HechoContable.Tipo.deOrigen(origenTipo)
                    .map(tipo -> reverso ? HechoContable.ANULACION : tipo.name())
                    .orElse("");
            if (hecho.isEmpty()) {
                return ajeno(registro, origenTipo);
            }
            return new AsientoRegistrado(
                    UUID.fromString(cabecera(registro, "event_id")),
                    UUID.fromString(clave(registro)),
                    origenTipo,
                    UUID.fromString(texto(cuerpo, "origenId")),
                    hecho);
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer", ilegible);
        }
    }

    /** De otro servicio: alcanza con su origen, que {@link EnlazarAsiento} descarta. */
    private static AsientoRegistrado ajeno(ConsumerRecord<String, String> registro, String origenTipo) {
        return new AsientoRegistrado(
                UUID.fromString(cabecera(registro, "event_id")),
                UUID.fromString(clave(registro)),
                origenTipo,
                SIN_ORIGEN,
                "");
    }

    /** La clave del mensaje es el agregado del evento: el id del asiento. */
    private static String clave(ConsumerRecord<String, String> registro) {
        if (registro.key() == null || registro.key().isBlank()) {
            throw new IllegalArgumentException("El evento no trae el id del asiento");
        }
        return registro.key();
    }

    private static String texto(JsonNode cuerpo, String campo) {
        JsonNode v = cuerpo.path(campo);
        if (!v.isTextual() || v.asText().isBlank()) {
            throw new IllegalArgumentException("Falta el campo " + campo);
        }
        return v.asText();
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
