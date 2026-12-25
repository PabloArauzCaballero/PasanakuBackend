package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.RetiroIgualRepositorio;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Condicion 181 · una app o un portal que perdio la respuesta y su clave vuelve a pedir lo mismo con otra. No se prohibe: se avisa, y si
 * es otro la persona lo dice. Con la billetera ya bloqueada, dos pedidos a la vez tambien se ven.
 */
final class RetiroIgual {

    /** La misma ventana con que la app avisa de un pago igual. */
    private static final Duration VENTANA = Duration.ofMinutes(10);

    private final RetiroIgualRepositorio iguales = new RetiroIgualRepositorio();

    void exigirQueNoHaya(
            DSLContext dsl, UUID cuenta, CU11RetirarSaldo.EntradaRetiro entrada, OffsetDateTime ahora) {
        iguales.buscar(dsl, cuenta, entrada.instrumentoDestinoId(), entrada.monto(), ahora.minus(VENTANA))
                .ifPresent(igual -> {
                    throw new ErrorDeNegocio(
                            CodigoError.de(11, 25),
                            "Ya pediste un retiro igual hace poco. No se pidio otro: si este es distinto, confirmalo.",
                            Map.of(
                                    "ordenRetiroId", igual.ordenId().toString(),
                                    "estado", igual.estado(),
                                    "pedidoEn", igual.pedidoEn().toInstant().toString()));
                });
    }
}
