package bo.aportaya.cumplimiento.aplicacion;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Las operaciones de una persona en una ventana, tal como las tiene quien mueve el dinero (H3.S5.M3), en su equivalente en
 * dolares con el tipo de cambio ya aplicado por el dueño (R-UIF-04). Solo montos: el detector no necesita saber mas.
 *
 * <p>Contrato esperado del dueno (nucleo-financiero todavia no lo expone): vacio = no se pudo saber (caido, timeout, 4xx/5xx,
 * cuerpo ilegible); el detector no decide y el aviso se reintenta. Hoy solo existe el DOBLE de las pruebas (regla 65).
 */
@FunctionalInterface
public interface HistorialDeOperaciones {

    Optional<List<BigDecimal>> montosUsd(
            UUID usuarioId, OffsetDateTime desde, OffsetDateTime hasta, UUID sinContarOperacion);
}
