package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeDevolucionDelFondo;
import bo.aportaya.nucleofinanciero.aplicacion.DevolucionDelFondoEvento;
import bo.aportaya.nucleofinanciero.aplicacion.DevolucionDelFondoEvento.Beneficiario;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.ArrayList;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link ConsumoDeDevolucionDelFondo}: lee el sobre de {@code garantia.fondo_devuelto} y se lo
 * entrega. No decide nada. Un mensaje al que le falta una cabecera o un campo, con un id que no es UUID, un importe mal
 * formado o una moneda desconocida se RECHAZA (excepcion): perder en silencio una devolucion deja a la persona sin su
 * dinero.
 *
 * <p>Va con la MISMA bandera que el asiento de esta devolucion ({@code consumo-de-asientos.habilitado}, apagada por
 * omision hasta que contabilidad confirme el mapeo de cuentas): si el mayor no registra el asiento, las billeteras
 * tampoco se mueven, y las dos fuentes no divergen.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
public class ConsumidorDeDevolucionDelFondoKafka {

    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeDevolucionDelFondoKafka.class);

    private final ConsumoDeDevolucionDelFondo consumo;

    public ConsumidorDeDevolucionDelFondoKafka(ConsumoDeDevolucionDelFondo consumo) {
        this.consumo = consumo;
    }

    @KafkaListener(
            topics = {"aportaya.garantia.fondo_devuelto", "aportaya.garantia.fondo_devuelto.atrasados"},
            groupId = "${spring.application.name}-fondo-devuelto-billeteras")
    public void alRecibir(ConsumerRecord<String, String> registro) {
        DevolucionDelFondoEvento evento = leer(registro);
        var salida = consumo.procesar(evento);
        // Identificadores y resultados, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info(
                "fondo {} devuelto -> {} ({} billetera(s))",
                evento.fondoId(),
                salida.resultado(),
                salida.transacciones().size());
    }

    static DevolucionDelFondoEvento leer(ConsumerRecord<String, String> registro) {
        try {
            var sobre = SobreDeEvento.de(registro);
            var beneficiarios = new ArrayList<Beneficiario>();
            for (var d : sobre.lista("devoluciones")) {
                Moneda moneda = Moneda.valueOf(texto(d, "moneda"));
                beneficiarios.add(new Beneficiario(
                        UUID.fromString(texto(d, "participanteId")),
                        UUID.fromString(texto(d, "usuarioId")),
                        Dinero.de(texto(d, "monto"), moneda)));
            }
            return new DevolucionDelFondoEvento(
                    sobre.eventoId(),
                    sobre.correlationId(),
                    fondoDe(registro),
                    sobre.uuid("grupoId"),
                    java.util.List.copyOf(beneficiarios));
        } catch (IllegalArgumentException | ErrorDeDominio | ArithmeticException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
        }
    }

    private static String texto(com.fasterxml.jackson.databind.JsonNode nodo, String campo) {
        if (!nodo.hasNonNull(campo) || nodo.get(campo).asText().isBlank()) {
            throw new IllegalArgumentException("El evento no trae " + campo);
        }
        return nodo.get(campo).asText();
    }

    /** La clave de particion del outbox es el agregado: aqui, el fondo (garantia emite con agregado = fondo). */
    private static UUID fondoDe(ConsumerRecord<String, String> registro) {
        if (registro.key() == null || registro.key().isBlank()) {
            throw new IllegalArgumentException("El evento no trae la clave del fondo");
        }
        return UUID.fromString(registro.key());
    }
}
