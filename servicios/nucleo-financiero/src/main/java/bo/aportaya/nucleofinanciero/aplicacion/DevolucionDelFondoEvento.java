package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.List;
import java.util.UUID;

/**
 * Lo que {@code garantia.fondo_devuelto} trae sobre A QUIEN le vuelve cuanto (D24), ya con tipos: el borde con Kafka
 * valida y convierte. Un evento anterior a este campo llega con la lista vacia.
 */
public record DevolucionDelFondoEvento(
        UUID eventoId, UUID correlationId, UUID fondoId, UUID grupoId, List<Beneficiario> beneficiarios) {

    /** Un beneficiario: su participante en el grupo, su usuario (el dueno de la billetera) y cuanto recibe. */
    public record Beneficiario(UUID participanteId, UUID usuarioId, Dinero monto) {}
}
