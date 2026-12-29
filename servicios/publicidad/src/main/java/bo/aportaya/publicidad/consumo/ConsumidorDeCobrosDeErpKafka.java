package bo.aportaya.publicidad.consumo;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.publicidad.infraestructura.NotaDeCreditoRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Lo que publicidad necesita saber de {@code erp} para no corregir una factura ya cobrada: que cuenta por cobrar le
 * corresponde, si recibio algun cobro y si dejo de cobrar (nota de credito o anulacion). Las escrituras son idempotentes y
 * admiten llegar en cualquier orden.
 */
@Component
public class ConsumidorDeCobrosDeErpKafka {

    static final String CUENTA_ABIERTA = "aportaya.erp.cuenta_de_publicidad_abierta";
    static final String COBRO = "aportaya.erp.cobro_registrado";
    static final String NOTA = "aportaya.erp.nota_de_publicidad_emitida";
    static final String ANULADA = "aportaya.erp.cuenta_de_publicidad_anulada";
    static final String SIN_COBROS = "aportaya.erp.cuenta_de_publicidad_sin_cobros";
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Datos datos;
    private final NotaDeCreditoRepositorio notas;
    private final Reloj reloj;
    private final TransactionTemplate transaccion;

    public ConsumidorDeCobrosDeErpKafka(
            Datos datos, NotaDeCreditoRepositorio notas, Reloj reloj, PlatformTransactionManager tx) {
        this.datos = datos;
        this.notas = notas;
        this.reloj = reloj;
        this.transaccion = new TransactionTemplate(tx);
    }

    @KafkaListener(
            topics = {CUENTA_ABIERTA, COBRO, NOTA, ANULADA, SIN_COBROS},
            groupId = "${spring.application.name}-cobros")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        Header h = registro.headers().lastHeader("correlation_id");
        if (h == null || h.value() == null) {
            throw new IllegalArgumentException("Falta la cabecera correlation_id");
        }
        procesar(registro.topic(), new String(h.value(), StandardCharsets.UTF_8), registro.value());
    }

    /** Separado del borde para probarlo sin Kafka. */
    public void procesar(String topico, String correlationId, String cuerpo) {
        JsonNode e;
        try {
            e = JSON.readTree(cuerpo);
        } catch (Exception ilegible) {
            throw new IllegalArgumentException("Evento de erp ilegible en " + topico, ilegible);
        }
        UUID cuentaPorCobrar = UUID.fromString(e.path("cuentaPorCobrarId").asText());
        ContextoSesion sistema = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(correlationId));
        transaccion.executeWithoutResult(t -> datos.conContexto(sistema, dsl -> {
            if (CUENTA_ABIERTA.equals(topico)) {
                notas.anotarCuenta(
                        dsl,
                        cuentaPorCobrar,
                        UUID.fromString(e.path("facturaPublicidadId").asText()));
            } else if (SIN_COBROS.equals(topico)) {
                notas.anotarSinCobros(dsl, cuentaPorCobrar);
            } else if (NOTA.equals(topico) || ANULADA.equals(topico)) {
                notas.anotarNotaEmitida(
                        dsl,
                        cuentaPorCobrar,
                        UUID.fromString(e.path("facturaPublicidadId").asText()),
                        reloj.ahora().atOffset(ZoneOffset.UTC));
            } else {
                notas.anotarCobro(dsl, cuentaPorCobrar, reloj.ahora().atOffset(ZoneOffset.UTC));
            }
            return null;
        }));
    }
}
