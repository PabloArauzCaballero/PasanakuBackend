package bo.aportaya.publicidad.consumo;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Un pago con QR en el local de un negocio. Nucleo sabe que se pago y publicidad sabe quien atiende sus ventas: de ahi sale
 * {@code venta_en_local}, que notificaciones le avisa a cada uno. Sin importe ni datos de quien pago. Un pago entre personas
 * no trae negocio y no publica nada. El aviso se guarda con el consumo: repetido, sale una vez.
 *
 * <p>El grupo lee el topico desde el principio: un cobro de hace mas de {@code antiguedad-maxima}, o sin hora legible, no se
 * avisa. Sin ese corte, al desplegar se anunciarian como de hoy cobros viejos.
 */
@Component
public class ConsumidorDeVentasEnElLocalKafka {

    static final String CONSUMIDOR = "publicidad.socios.venta_en_local";
    /** El tope por evento del pacto. Con mas personas salen varios: a nadie se lo deja sin aviso. */
    static final int DESTINATARIOS_POR_EVENTO = 20;

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeVentasEnElLocalKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final VinculosDelSocioRepositorio vinculos;
    private final Outbox outbox;
    private final Consumidos consumidos = new Consumidos("publicidad");
    private final Reloj reloj;
    private final Duration antiguedadMaxima;

    public ConsumidorDeVentasEnElLocalKafka(
            Datos datos,
            PlatformTransactionManager tx,
            VinculosDelSocioRepositorio vinculos,
            Outbox outbox,
            Reloj reloj,
            @Value("${aportaya.publicidad.venta-en-local.antiguedad-maxima}") Duration antiguedadMaxima) {
        this.reloj = reloj;
        this.antiguedadMaxima = antiguedadMaxima;
        this.datos = datos;
        this.transaccion = new TransactionTemplate(tx);
        this.vinculos = vinculos;
        this.outbox = outbox;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.qr_pagado",
            groupId = "${spring.application.name}-ventas-en-el-local")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(
                UUID.fromString(cabecera(registro, "event_id")),
                UUID.fromString(cabecera(registro, "correlation_id")),
                horaDelCobro(registro),
                registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve a cuantas personas se les avisa. */
    public int procesar(UUID eventoId, UUID correlationId, Instant ocurridoEn, String cuerpo) {
        JsonNode e = leer(cuerpo);
        if (ocurridoEn == null || ocurridoEn.isBefore(reloj.ahora().minus(antiguedadMaxima))) {
            BITACORA.info("cobro en el local sin hora o viejo: no se avisa (evento {})", eventoId);
            return 0;
        }
        String negocio = e.path("socioComercialId").asText("");
        if (negocio.isBlank()) {
            return 0; // pago entre personas
        }
        UUID socioId = UUID.fromString(negocio);
        UUID transaccionId = UUID.fromString(e.path("transaccionId").asText());
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        Integer avisados = transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return 0; // ya procesado
            }
            // Un pago por QR no dice en que sucursal fue: se avisa a quien atiende las ventas de todas.
            List<UUID> personas =
                    Datos.comoSistema(dsl, () -> vinculos.quienesAtiendenVentas(dsl, socioId, Optional.empty()));
            if (personas.isEmpty()) {
                BITACORA.warn("negocio {}: cobro en el local y nadie puede recibir el aviso", socioId);
            }
            for (int i = 0; i < personas.size(); i += DESTINATARIOS_POR_EVENTO) {
                var grupo = personas.subList(i, Math.min(personas.size(), i + DESTINATARIOS_POR_EVENTO));
                outbox.emitir(
                        dsl,
                        new EventoDominio(
                                "publicidad.venta_en_local",
                                "venta_en_local",
                                transaccionId,
                                Map.of(
                                        "transaccionId",
                                        transaccionId.toString(),
                                        "socioId",
                                        socioId.toString(),
                                        "destinatariosDelNegocio",
                                        grupo.stream().map(UUID::toString).toList(),
                                        "ocurridoEn",
                                        ocurridoEn.toString()),
                                correlationId));
            }
            return personas.size();
        }));
        return avisados == null ? 0 : avisados;
    }

    private static Instant horaDelCobro(ConsumerRecord<String, String> registro) {
        Header h = registro.headers().lastHeader("occurred_at");
        if (h == null || h.value() == null) {
            return null;
        }
        try {
            return Instant.parse(new String(h.value(), StandardCharsets.UTF_8));
        } catch (DateTimeParseException ilegible) {
            return null;
        }
    }

    private static JsonNode leer(String cuerpo) {
        try {
            JsonNode e = JSON.readTree(cuerpo == null ? "" : cuerpo);
            if (e == null || !e.isObject()) {
                throw new IllegalArgumentException("qr_pagado ilegible");
            }
            return e;
        } catch (JsonProcessingException ilegible) {
            throw new IllegalArgumentException("qr_pagado ilegible", ilegible);
        }
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
