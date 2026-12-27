package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.MDC;

/**
 * El aviso de que una transaccion quedo escrita en el libro: sale por outbox en la misma transaccion, asi que existe si y
 * solo si el movimiento se confirmo.
 *
 * <p>Lleva solo el identificador. Ni importe, ni titular, ni tipo: quien tenga que saberlos los pregunta por contrato con
 * su identidad de servicio (regla 90.2.1). Lo emite el libro y no cada caso de uso porque es el unico punto por el que
 * pasan todas; una operacion nueva queda cubierta sin que nadie se acuerde de avisar.
 */
final class TransaccionAplicada {

    static final String TIPO = "nucleo_financiero.transaccion_aplicada";

    private TransaccionAplicada() {}

    static void avisar(DSLContext dsl, UUID transaccionId) {
        new Outbox("nucleo_financiero").emitir(dsl, de(transaccionId));
    }

    static EventoDominio de(UUID transaccionId) {
        UUID correlacion =
                Traza.canonico(MDC.get("trazaId")).map(UUID::fromString).orElse(transaccionId);
        return new EventoDominio(
                "nucleo_financiero.transaccion_aplicada",
                "transaccion_billetera",
                transaccionId,
                Map.of("transaccionId", transaccionId.toString()),
                correlacion);
    }
}
