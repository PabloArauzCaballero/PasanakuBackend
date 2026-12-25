package bo.aportaya.notificaciones.consumo;

import static bo.aportaya.notificaciones.consumo.ConsumidorDeHechosConsultadosKafka.cuerpo;
import static bo.aportaya.notificaciones.consumo.ConsumidorDeHechosConsultadosKafka.eventoId;
import static bo.aportaya.notificaciones.consumo.ConsumidorDeHechosConsultadosKafka.monto;
import static bo.aportaya.notificaciones.consumo.ConsumidorDeHechosConsultadosKafka.texto;
import static bo.aportaya.notificaciones.consumo.ConsumidorDeHechosConsultadosKafka.uuid;

import bo.aportaya.notificaciones.aplicacion.AvisoDeEntregaDevuelta;
import bo.aportaya.notificaciones.aplicacion.AvisoDeEntregaDevuelta.DesembolsoDevuelto;
import bo.aportaya.notificaciones.aplicacion.AvisoDeEntregaDevuelta.Resultado;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link AvisoDeEntregaDevuelta}. Contrato:
 * {@code contratos/pactos/entregas-notificaciones-desembolso-devuelto.json}. Mal formado ⇒ {@link IllegalArgumentException} (cola
 * muerta sin reintento, B-13). SIN interruptor: que la plata volvio del banco se avisa siempre.
 */
@Component
public class ConsumidorDeEntregaDevueltaKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeEntregaDevueltaKafka.class);

    private final AvisoDeEntregaDevuelta aviso;

    public ConsumidorDeEntregaDevueltaKafka(AvisoDeEntregaDevuelta aviso) {
        this.aviso = aviso;
    }

    @KafkaListener(
            topics = "aportaya.entregas.desembolso_devuelto",
            groupId = "${spring.application.name}-avisos-devolucion")
    public void alDevolverDesembolso(ConsumerRecord<String, String> registro) {
        DesembolsoDevuelto hecho = leer(registro);
        var resultado = aviso.avisar(hecho, ConsumidorDeAvisosDelCicloKafka.contexto(registro));
        // Identificadores y resultado; nunca datos de personas (regla 90.2.1).
        if (resultado == Resultado.SIN_DESTINATARIO) {
            BITACORA.warn("desembolso devuelto {}: no se sabe a quien avisar", hecho.ordenId());
        }
        BITACORA.info("desembolso devuelto {} (orden {}) -> {}", hecho.eventoId(), hecho.ordenId(), resultado);
    }

    static DesembolsoDevuelto leer(ConsumerRecord<String, String> registro) {
        var cuerpo = cuerpo(registro);
        return new DesembolsoDevuelto(
                eventoId(registro),
                uuid(cuerpo, "ordenId"),
                cuerpo.hasNonNull("usuarioId") ? Optional.of(uuid(cuerpo, "usuarioId")) : Optional.empty(),
                monto(cuerpo),
                Moneda.valueOf(texto(cuerpo, "moneda")).name(),
                texto(cuerpo, "motivo"));
    }
}
