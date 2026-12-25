package bo.aportaya.publicidad.consumo;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.socios.infraestructura.VinculosDelSocioRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Control contra fraude (CU-149): cambio la cuenta que recibe la plata de un negocio. Nucleo sabe que cambio y publicidad
 * sabe quien maneja la caja: de ahi sale {@code cuenta_de_negocio_cambiada}, que notificaciones le avisa a cada uno, tambien
 * a quien hizo el cambio. Nada del numero ni del titular. El aviso se guarda con el consumo: repetido, sale una vez.
 */
@Component
public class ConsumidorDeCuentasDeNegocioKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCuentasDeNegocioKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    static final String CONSUMIDOR = "publicidad.socios.cuenta_de_negocio_registrada";
    /** El tope por evento del pacto. Con mas personas salen varios: a nadie se lo deja sin aviso. */
    static final int DESTINATARIOS_POR_EVENTO = 20;

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final VinculosDelSocioRepositorio vinculos;
    private final Outbox outbox;
    private final Counter sinDestinatario;
    private final Consumidos consumidos = new Consumidos("publicidad");

    public ConsumidorDeCuentasDeNegocioKafka(
            Datos datos,
            PlatformTransactionManager tx,
            VinculosDelSocioRepositorio vinculos,
            Outbox outbox,
            MeterRegistry metricas) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(tx);
        this.vinculos = vinculos;
        this.outbox = outbox;
        this.sinDestinatario = Counter.builder("aportaya.publicidad.cuenta_de_negocio.sin_destinatario")
                .description("Cambios de la cuenta de un negocio que nadie del negocio pudo recibir")
                .register(metricas);
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.cuenta_de_negocio_registrada",
            groupId = "${spring.application.name}-cuentas-de-negocio")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(
                UUID.fromString(cabecera(registro, "event_id")),
                UUID.fromString(cabecera(registro, "correlation_id")),
                Instant.parse(cabecera(registro, "occurred_at")),
                registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve a cuantas personas se les avisa. */
    public int procesar(UUID eventoId, UUID correlationId, Instant ocurridoEn, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("cuenta_de_negocio_registrada ilegible", ilegible);
        }
        UUID socioId = UUID.fromString(e.path("socioComercialId").asText());
        UUID instrumentoId = UUID.fromString(e.path("instrumentoId").asText());
        String motivo = e.path("motivo").asText();
        if (!List.of("ALTA", "CAMBIO").contains(motivo)) {
            throw new IllegalArgumentException("cuenta_de_negocio_registrada con un motivo desconocido");
        }
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        Integer avisados = transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return 0; // ya procesado
            }
            List<UUID> personas = Datos.comoSistema(dsl, () -> {
                if (!vinculos.existeSocio(dsl, socioId)) {
                    throw new IllegalStateException("cuenta de un negocio desconocido: " + socioId);
                }
                return vinculos.quienesManejanLaCaja(dsl, socioId);
            });
            if (personas.isEmpty()) {
                sinDestinatario.increment();
                BITACORA.warn(
                        "negocio {}: cambio su cuenta ({}) y nadie del negocio puede recibir el aviso",
                        socioId,
                        motivo);
            }
            for (int i = 0; i < personas.size(); i += DESTINATARIOS_POR_EVENTO) {
                var grupo = personas.subList(i, Math.min(personas.size(), i + DESTINATARIOS_POR_EVENTO));
                publicar(dsl, socioId, instrumentoId, motivo, ocurridoEn, grupo, correlationId);
            }
            return personas.size();
        }));
        if (avisados != null && avisados > 0) {
            BITACORA.info("negocio {}: aviso de {} de su cuenta para {} personas", socioId, motivo, avisados);
        }
        return avisados == null ? 0 : avisados;
    }

    private void publicar(
            DSLContext dsl,
            UUID socioId,
            UUID instrumentoId,
            String motivo,
            Instant ocurridoEn,
            List<UUID> personas,
            UUID correlationId) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "publicidad.cuenta_de_negocio_cambiada",
                        "socio_comercial",
                        socioId,
                        Map.of(
                                "instrumentoId", instrumentoId.toString(),
                                "socioId", socioId.toString(),
                                "destinatariosDelNegocio",
                                        personas.stream().map(UUID::toString).toList(),
                                "motivo", motivo,
                                "ocurridoEn", ocurridoEn.toString()),
                        correlationId));
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
