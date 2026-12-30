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
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-245 · nucleo va a cobrarle a un negocio plata de un pago anulado y pregunta a quien avisar: a quienes manejan su caja,
 * los mismos que reciben el aviso de un cambio de cuenta.
 */
@Component
public class ConsumidorDeCobrosANegociosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCobrosANegociosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    static final String CONSUMIDOR = "publicidad.socios.restitucion_de_negocio_por_avisar";

    private final Datos datos;
    private final TransactionTemplate transaccion;
    private final VinculosDelSocioRepositorio vinculos;
    private final Outbox outbox;
    private final Consumidos consumidos = new Consumidos("publicidad");

    public ConsumidorDeCobrosANegociosKafka(
            Datos datos, PlatformTransactionManager tx, VinculosDelSocioRepositorio vinculos, Outbox outbox) {
        this.datos = datos;
        this.transaccion = new TransactionTemplate(tx);
        this.vinculos = vinculos;
        this.outbox = outbox;
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.restitucion_de_negocio_por_avisar",
            groupId = "${spring.application.name}-cobros-a-negocios")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(
                UUID.fromString(cabecera(registro, "event_id")),
                UUID.fromString(cabecera(registro, "correlation_id")),
                registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve a cuantas personas se les avisa. */
    public int procesar(UUID eventoId, UUID correlationId, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("restitucion_de_negocio_por_avisar ilegible", ilegible);
        }
        UUID referencia = UUID.fromString(e.path("referenciaId").asText());
        UUID socioId = UUID.fromString(e.path("socioId").asText());
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        Integer avisados = transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return 0;
            }
            List<UUID> personas = Datos.comoSistema(dsl, () -> vinculos.quienesManejanLaCaja(dsl, socioId));
            if (personas.isEmpty()) {
                // Sin aviso no se cobra: el caso queda frenado en nucleo hasta que alguien lo represente.
                BITACORA.warn("negocio {}: hay un cobro por avisar y nadie del negocio puede recibirlo", socioId);
                return 0;
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            "publicidad.restitucion_de_negocio_por_avisar",
                            "socio_comercial",
                            socioId,
                            Map.of(
                                    "referenciaId", referencia.toString(),
                                    "socioId", socioId.toString(),
                                    "destinatariosDelNegocio",
                                            personas.stream()
                                                    .map(UUID::toString)
                                                    .toList()),
                            correlationId));
            return personas.size();
        }));
        return avisados == null ? 0 : avisados;
    }

    private static String cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return new String(h.value(), StandardCharsets.UTF_8);
    }
}
