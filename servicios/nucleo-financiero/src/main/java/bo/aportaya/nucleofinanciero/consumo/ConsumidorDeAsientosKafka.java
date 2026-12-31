package bo.aportaya.nucleofinanciero.consumo;

import bo.aportaya.nucleofinanciero.aplicacion.AsentarConBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.AsentarRecuperacionDelFondo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.EventoRecibido;
import bo.aportaya.nucleofinanciero.aplicacion.ReversarConBilletera;
import bo.aportaya.nucleofinanciero.dominio.HechoConBilletera;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * El borde con Kafka de {@link ConsumoDeAsientos}: lee el sobre del evento y se lo entrega.
 *
 * <p>No decide nada: el envelope de {@code Relevo} trae {@code event_id}, {@code type} y
 * {@code correlation_id} en cabeceras y el payload JSON del hecho en el cuerpo. Un mensaje al que le falta
 * una cabecera o cuyo cuerpo no es JSON se RECHAZA (excepcion) en vez de ignorarse: perder en silencio
 * un asiento es el peor de los fallos de un libro.
 *
 * <p><b>Apagado por omision</b> ({@code aportaya.contabilidad.consumo-de-asientos.habilitado}): sin el
 * mapeo de cuentas logicas a codigos del plan (decision de contabilidad, ambiguedad A5) cada evento
 * seria rechazado. Se enciende cuando ese mapeo existe. El manejo de errores es el del contenedor de
 * Spring Kafka (reintentos y descarte tras agotarlos): una cola de mensajes muertos con alerta es la
 * decision pendiente de operaciones; mientras tanto el rechazo deja traza y NO marca el evento como
 * consumido, asi que reprocesar el tema repite solo lo que falto.
 */
@Component
@ConditionalOnProperty(name = "aportaya.contabilidad.consumo-de-asientos.habilitado", havingValue = "true")
public class ConsumidorDeAsientosKafka {

    private static final String GRUPO = "${spring.application.name}-asientos";
    private static final Logger BITACORA = LoggerFactory.getLogger(ConsumidorDeAsientosKafka.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final ConsumoDeAsientos consumo;
    private final AsentarConBilletera conBilletera;
    private final ReversarConBilletera devueltas;

    private final AsentarRecuperacionDelFondo recuperaciones;

    public ConsumidorDeAsientosKafka(
            ConsumoDeAsientos consumo,
            AsentarConBilletera conBilletera,
            ReversarConBilletera devueltas,
            AsentarRecuperacionDelFondo recuperaciones) {
        this.recuperaciones = recuperaciones;
        this.consumo = consumo;
        this.conBilletera = conBilletera;
        this.devueltas = devueltas;
    }

    @KafkaListener(
            // F2.L1.M01 (P-04): sin respaldo ni cobertura empresarial. La empresa no pone plata por quien no
            // pago, asi que los eventos garantia.respaldo_* y garantia.cobertura_empresarial_* siguen SIN
            // consumidor: aunque alguien los publique, no entra ningun asiento contra la caja de la empresa.
            // D24 (Pablo): los movimientos del FONDO de garantia si van al mayor, y es plata de los participantes,
            // no de la empresa: se repone solo garantia.fondo_devuelto, con el asiento que el propio fondo propone.
            topics = {
                // La comision devengada: tarifas propone D comisiones por cobrar / H ingreso e impuesto (H1.S2.M1).
                "aportaya.tarifas.comision_devengada",
                // La devolucion del fondo al cerrar el grupo: D reserva del fondo / H saldo de usuarios (D24).
                "aportaya.garantia.fondo_devuelto",
                // D24 · F1.L5: los demas movimientos del fondo de garantia que garantia ESCRIBE y propone al mayor. El
                // aporte y el recargo van en sus propios eventos; la devolucion NO se repite en fondo_cerrado.
                "aportaya.garantia.cobertura_aplicada",
                "aportaya.garantia.deuda_abonada",
                "aportaya.garantia.cobertura_reintegrada",
                "aportaya.garantia.partida_devuelta",
                "aportaya.garantia.recargo_aplicado",
                "aportaya.garantia.recargo_anulado",
                "aportaya.garantia.fondo_cerrado",
                // CU-173: plata confirmada por la pasarela que no se pudo acreditar: D custodia / H pagos por aplicar.
                "aportaya.aportes.pago_por_aplicar_registrado",
                // Los mismos hechos, vueltos a mandar desde la bandeja porque Kafka ya no los guardaba. Tema aparte: en
                // el comun,
                // notificaciones y transparencia los tomarian por nuevos.
                "aportaya.garantia.fondo_devuelto.atrasados",
                "aportaya.garantia.cobertura_aplicada.atrasados",
                "aportaya.garantia.deuda_abonada.atrasados",
                "aportaya.garantia.cobertura_reintegrada.atrasados",
                "aportaya.garantia.partida_devuelta.atrasados",
                "aportaya.garantia.recargo_aplicado.atrasados",
                "aportaya.garantia.recargo_anulado.atrasados",
                "aportaya.garantia.fondo_cerrado.atrasados",
                "aportaya.aportes.pago_por_aplicar_registrado.atrasados",
                "aportaya.tarifas.comision_devengada.atrasados"
            },
            groupId = GRUPO)
    public void alRecibir(ConsumerRecord<String, String> registro) {
        asentar(registro);
    }

    /**
     * El desembolso que el proveedor CONFIRMO. Oyente propio: una entrega cubierta con el fondo espera su cobertura, que llega por
     * otro tema. En un mismo oyente, los reintentos de la entrega no dejaban leer la cobertura, y la entrega terminaba en la cola
     * muerta. Mismo grupo que el otro, para seguir desde donde ya se habia leido.
     */
    @KafkaListener(
            topics = {
                "aportaya.entregas.desembolso_acreditado",
                // La reenviada tambien espera su cobertura: por el mismo motivo no va con las demas.
                "aportaya.entregas.desembolso_acreditado.atrasados"
            },
            groupId = GRUPO)
    public void alEntregar(ConsumerRecord<String, String> registro) {
        asentar(registro);
    }

    private void asentar(ConsumerRecord<String, String> registro) {
        var evento = leer(registro);
        String resultado = aplicar(evento);
        // Identificadores, nunca importes ni datos de personas (regla 90.2).
        BITACORA.info("evento {} ({}) -> {}", evento.eventoId(), evento.tipo(), resultado);
    }

    /**
     * CU-173 · ese pago se acredito a su cuota, o se anulo: el contra-asiento. En OTRO oyente, con su hilo: si llega antes que el
     * asiento que deshace se reintenta, y mientras tanto el hilo no lee los demas temas, tampoco el que esta esperando.
     */
    @KafkaListener(
            topics = {
                "aportaya.aportes.pago_por_aplicar_reversada",
                "aportaya.aportes.pago_por_aplicar_reversada.atrasados"
            },
            groupId = "${spring.application.name}-pagos-por-aplicar")
    public void alResolverUnPagoPorAplicar(ConsumerRecord<String, String> registro) {
        var evento = leer(registro);
        var resultado = consumo.procesar(evento).resultado();
        BITACORA.info("evento {} ({}) -> {}", evento.eventoId(), evento.tipo(), resultado);
    }

    /**
     * El banco devolvio una entrega. Va en OTRO oyente, con su hilo: el pago nuevo de esa entrega espera a esta devolucion, y
     * mientras un mensaje se reintenta el hilo no lee los demas temas. En el mismo oyente, el pago agotaba sus reintentos y
     * terminaba en la cola muerta con la devolucion ya publicada y sin leer.
     */
    @KafkaListener(
            topics = {"aportaya.entregas.entrega_reversada", "aportaya.entregas.entrega_reversada.atrasados"},
            groupId = "${spring.application.name}-entregas-devueltas")
    public void alDevolver(ConsumerRecord<String, String> registro) {
        var evento = leer(registro);
        var resultado = devueltas.procesar(evento).resultado();
        BITACORA.info("evento {} ({}) -> {}", evento.eventoId(), evento.tipo(), resultado);
    }

    /** La entrega y la cobertura ademas mueven la billetera, en la misma transaccion que su asiento. */
    private String aplicar(EventoRecibido evento) {
        // El pago de una deuda con el fondo tambien mueve billetera. Sin grupo es un aviso viejo: solo se asienta.
        if ((AsentarRecuperacionDelFondo.EVENTO.equals(evento.tipo())
                        || AsentarRecuperacionDelFondo.REINTEGRO.equals(evento.tipo())
                        || AsentarRecuperacionDelFondo.PARTIDA_DEVUELTA.equals(evento.tipo()))
                && evento.carga().hasNonNull("grupoId")) {
            return recuperaciones.procesar(evento).name();
        }
        return HechoConBilletera.delEvento(evento.tipo()).isPresent()
                ? conBilletera.procesar(evento).resultado().name()
                : consumo.procesar(evento).resultado().name();
    }

    static EventoRecibido leer(ConsumerRecord<String, String> registro) {
        try {
            return new EventoRecibido(
                    UUID.fromString(cabecera(registro, "event_id")),
                    cabecera(registro, "type"),
                    UUID.fromString(cabecera(registro, "correlation_id")),
                    JSON.readTree(registro.value()));
        } catch (JsonProcessingException | IllegalArgumentException ilegible) {
            throw new IllegalArgumentException("El evento no se puede leer: " + ilegible.getMessage(), ilegible);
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
