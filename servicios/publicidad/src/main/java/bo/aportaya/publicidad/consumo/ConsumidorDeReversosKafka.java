package bo.aportaya.publicidad.consumo;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import bo.aportaya.publicidad.aplicacion.AvisosDeCompra;
import bo.aportaya.publicidad.infraestructura.CompraAAliadoRepositorio;
import bo.aportaya.publicidad.infraestructura.ComprasAMediasRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
 * Un pago a un negocio que se reverso (CU-14): la compra lo dice, para que nadie la siga viendo cobrada. Pacto
 * {@code nucleo-financiero-publicidad-transaccion-reversada}. El origen de ese pago es la RETENCION de la compra, asi que se
 * busca por ella y no importa si el pago se conocio antes o despues. Idempotente por evento y por fila. Una compra
 * desconocida se rechaza: el contenedor reintenta y la manda a la cola muerta, a la vista.
 */
@Component
public class ConsumidorDeReversosKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeReversosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    static final String CONSUMIDOR = "publicidad.compras.transaccion_reversada";

    private final Datos datos;
    private final AvisosDeCompra avisos;
    private final CompraAAliadoRepositorio todas;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;
    private final ComprasAMediasRepositorio compras = new ComprasAMediasRepositorio();
    private final Consumidos consumidos = new Consumidos("publicidad");

    public ConsumidorDeReversosKafka(
            Datos datos,
            CompraAAliadoRepositorio todas,
            AvisosDeCompra avisos,
            PlatformTransactionManager tx,
            Reloj reloj) {
        this.todas = todas;
        this.avisos = avisos;
        this.datos = datos;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(tx);
    }

    @KafkaListener(
            topics = "aportaya.nucleo_financiero.transaccion_reversada",
            groupId = "${spring.application.name}-compras")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        procesar(cabecera(registro, "event_id"), cabecera(registro, "correlation_id"), registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. Devuelve si marco una compra. */
    public boolean procesar(UUID eventoId, UUID correlationId, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("transaccion_reversada ilegible", ilegible);
        }
        if (!"COMPRA_A_ALIADO".equals(e.path("origenTipo").asText())) {
            return false; // de otra cosa: no es de publicidad
        }
        UUID retencionId = UUID.fromString(e.path("origenId").asText());
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId.toString()));
        return Boolean.TRUE.equals(transaccion.execute(t -> datos.conContexto(sistema, dsl -> {
            if (!consumidos.registrar(dsl, eventoId, CONSUMIDOR)) {
                return false; // ya procesado
            }
            var ahora = OffsetDateTime.ofInstant(reloj.ahora(), ZoneOffset.UTC);
            Datos.comoSistema(dsl, () -> {
                var reverso = compras.pagoRevertido(dsl, retencionId, ahora)
                        .orElseThrow(
                                () -> new IllegalStateException("reverso de una retencion sin compra: " + retencionId));
                if (reverso.primero()) {
                    var compra = todas.ver(dsl, reverso.compraId()).orElseThrow();
                    avisos.decir(dsl, compra, AvisosDeCompra.Hecho.PAGO_REVERTIDO, sistema);
                }
                BITACORA.info("compra {}: su pago se reverso", reverso.compraId());
                return null;
            });
            return true;
        })));
    }

    private static UUID cabecera(ConsumerRecord<String, String> registro, String nombre) {
        Header h = registro.headers().lastHeader(nombre);
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera " + nombre);
        }
        return UUID.fromString(new String(h.value(), StandardCharsets.UTF_8));
    }
}
