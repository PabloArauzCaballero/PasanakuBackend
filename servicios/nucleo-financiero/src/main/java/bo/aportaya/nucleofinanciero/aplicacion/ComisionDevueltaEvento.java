package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que {@code tarifas.comision_devuelta} (CU-33, {@code CU33DevolverComision.autorizar}) trae, ya con tipos: el borde
 * con Kafka valida y convierte. {@code devolucionId} es el agregado del outbox (la clave del mensaje).
 *
 * <p>{@code moneda} es opcional solo por los eventos emitidos antes de que tarifas la agregara (2026-12-25): el mayor
 * usa la del devengo ya asentado y rechaza si el evento declara otra (regla 91.1.2).
 */
public record ComisionDevueltaEvento(
        UUID eventoId,
        UUID correlationId,
        UUID devolucionId,
        UUID devengoId,
        BigDecimal monto,
        Optional<Moneda> moneda,
        boolean total) {}
