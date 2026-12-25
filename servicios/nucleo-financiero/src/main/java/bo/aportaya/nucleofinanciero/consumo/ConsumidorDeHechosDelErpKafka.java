package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarHechosDelErp;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp;
import bo.aportaya.nucleofinanciero.dominio.HechoDelErp.Tipo;
import bo.aportaya.nucleofinanciero.infraestructura.HechosDelErpRepositorio.Anulacion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AsentarHechosDelErp}. Pactos: {@code erp-nucleo-financiero-hecho-contable} y
 * {@code -hecho-contable-anulado}.
 *
 * <p>Un aviso mal formado, desconocido o que contradice a uno ya guardado va a la cola muerta. Uno valido que todavia no se puede
 * asentar, no: ya esta guardado y lo reintenta {@code ReintentarHechosDelErp}. Oyente propio: si se traba, no frena a los demas.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
public class ConsumidorDeHechosDelErpKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeHechosDelErpKafka.class);

    private final AsentarHechosDelErp hechos;

    public ConsumidorDeHechosDelErpKafka(AsentarHechosDelErp hechos) {
        this.hechos = hechos;
    }

    @KafkaListener(
            topics = {"aportaya.erp.hecho_contable", "aportaya.erp.hecho_contable_anulado"},
            groupId = "${spring.application.name}-hechos-del-erp")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        EventoRecibido evento = ConsumidorDeAsientosKafka.leer(registro);
        Tipo tipo;
        UUID origenId;
        boolean nuevo;
        switch (evento.tipo()) {
            case "erp.hecho_contable" -> {
                HechoDelErp hecho = hecho(evento.carga());
                tipo = hecho.tipo();
                origenId = hecho.origenId();
                nuevo = hechos.recibir(hecho, evento.eventoId(), evento.correlationId());
            }
            case "erp.hecho_contable_anulado" -> {
                Anulacion anulacion = anulacion(evento.carga());
                tipo = anulacion.tipo();
                origenId = anulacion.origenId();
                nuevo = hechos.recibir(anulacion, evento.eventoId(), evento.correlationId());
            }
            default -> throw new IllegalArgumentException("Evento que este consumidor no espera: " + evento.tipo());
        }
        try {
            if (!nuevo) {
                boolean anulado = evento.tipo().equals("erp.hecho_contable_anulado");
                hechos.volverAAvisar(tipo.origen(), origenId, anulado, evento.correlationId());
            }
            hechos.asentar(tipo.origen(), origenId);
            BITACORA.info("{} {} en el libro, nuevo={}", tipo, origenId, nuevo);
        } catch (ErrorDeNegocio espera) {
            BITACORA.warn("{} {} guardado, sin asentar: {}", tipo, origenId, espera.getMessage());
        }
    }

    static HechoDelErp hecho(JsonNode carga) {
        return legible(() -> {
            Moneda moneda = Moneda.valueOf(texto(carga, "moneda"));
            Map<String, Dinero> conceptos = new HashMap<>();
            for (var c : carga.path("conceptos").properties()) {
                if (!c.getValue().isTextual()) {
                    throw new IllegalArgumentException("un importe no viaja como texto");
                }
                conceptos.put(c.getKey(), Dinero.de(c.getValue().asText(), moneda));
            }
            return new HechoDelErp(
                    tipo(carga),
                    UUID.fromString(texto(carga, "origenId")),
                    LocalDate.parse(texto(carga, "fecha")),
                    conceptos,
                    opcional(carga, "documentoTipo"),
                    opcional(carga, "documentoId").map(UUID::fromString),
                    opcional(carga, "cuentaGastoId").map(UUID::fromString),
                    opcional(carga, "centroCostoId").map(UUID::fromString));
        });
    }

    static Anulacion anulacion(JsonNode carga) {
        return legible(() -> new Anulacion(
                tipo(carga),
                UUID.fromString(texto(carga, "origenId")),
                UUID.fromString(texto(carga, "anulacionId")),
                LocalDate.parse(texto(carga, "fecha"))));
    }

    /** Lo ilegible no se reintenta: con {@link IllegalArgumentException} va directo a la cola muerta. */
    private static <T> T legible(java.util.function.Supplier<T> lectura) {
        try {
            return lectura.get();
        } catch (IllegalArgumentException | DateTimeException | ErrorDeDominio ilegible) {
            throw new IllegalArgumentException("El hecho del ERP no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static Tipo tipo(JsonNode carga) {
        Tipo tipo = Tipo.valueOf(texto(carga, "hecho"));
        if (!tipo.origen().name().equals(texto(carga, "origenTipo"))) {
            throw new IllegalArgumentException("el origen no es el de ese hecho");
        }
        return tipo;
    }

    private static String texto(JsonNode carga, String campo) {
        return opcional(carga, campo).orElseThrow(() -> new IllegalArgumentException("falta " + campo));
    }

    private static Optional<String> opcional(JsonNode carga, String campo) {
        return Optional.ofNullable(carga.path(campo).textValue()).filter(v -> !v.isBlank());
    }
}
