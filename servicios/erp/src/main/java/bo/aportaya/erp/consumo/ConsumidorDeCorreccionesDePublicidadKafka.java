package bo.aportaya.erp.consumo;

import static bo.aportaya.erp.consumo.ConsumidorDeFacturasDePublicidadKafka.cabecera;
import static bo.aportaya.erp.consumo.ConsumidorDeFacturasDePublicidadKafka.cuerpo;
import static bo.aportaya.erp.consumo.ConsumidorDeFacturasDePublicidadKafka.importe;
import static bo.aportaya.erp.consumo.ConsumidorDeFacturasDePublicidadKafka.texto;

import bo.aportaya.erp.aplicacion.CuentaPorFacturaDePublicidad;
import bo.aportaya.erp.aplicacion.NotaDeCreditoDePublicidad;
import bo.aportaya.erp.aplicacion.NotaDeCreditoDePublicidad.Correccion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** El borde con Kafka de {@link NotaDeCreditoDePublicidad}. Se enciende junto con las cuentas de esas facturas. */
@Component
@ConditionalOnProperty(name = CuentaPorFacturaDePublicidad.INTERRUPTOR, havingValue = "true")
public class ConsumidorDeCorreccionesDePublicidadKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeCorreccionesDePublicidadKafka.class);

    private final NotaDeCreditoDePublicidad notas;

    public ConsumidorDeCorreccionesDePublicidadKafka(NotaDeCreditoDePublicidad notas) {
        this.notas = notas;
    }

    @KafkaListener(
            topics = "aportaya.publicidad.factura_publicidad_corregida",
            groupId = "${spring.application.name}-correcciones-publicidad")
    public void alCorregir(ConsumerRecord<String, String> registro) {
        Correccion correccion = leer(registro);
        var traza =
                new Traza(UUID.fromString(cabecera(registro, "correlation_id")).toString());
        var sistema = ContextoSesion.deSistema(ConsumidorDeFacturasDePublicidadKafka.PROCESO, traza);
        notas.anotar(correccion, sistema);
        var resultado = notas.emitir(correccion, sistema);
        BITACORA.info(
                "correccion {} de la factura de publicidad {} -> {}",
                correccion.ajusteId(),
                correccion.facturaId(),
                resultado);
    }

    static Correccion leer(ConsumerRecord<String, String> registro) {
        var cuerpo = cuerpo(registro);
        return new Correccion(
                UUID.fromString(texto(cuerpo, "ajusteId")),
                UUID.fromString(texto(cuerpo, "facturaPublicidadId")),
                importe(cuerpo, "monto"),
                Moneda.valueOf(texto(cuerpo, "moneda")));
    }
}
