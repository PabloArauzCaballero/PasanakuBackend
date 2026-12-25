package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Vinculos;
import bo.aportaya.plataforma.dominio.Dinero;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que {@code aportes.aporte_cobrado} trae, ya con tipos: el borde con Kafka valida y convierte. {@code tipo} es
 * opcional porque los eventos publicados antes de 2026-10-16 no lo traen: sin él, el cobro va al grupo
 * ({@link DestinoDelCobro}). {@code fondoNoAlcanzo} (D34, v3 del pacto) solo importa en un recargo: si el fondo del grupo
 * no alcanzo a cubrir la cuota de origen, lo cobrado va a quien esperó; ausente, va al fondo del grupo. {@code participanteId}: con qué participación
 * aportó; quien se va de un grupo y vuelve tiene dos (CU-215).
 */
public record AporteCobrado(
        UUID eventoId,
        UUID correlationId,
        UUID pagoId,
        UUID obligacionId,
        UUID grupoId,
        UUID usuarioId,
        Dinero monto,
        String canal,
        Optional<String> tipo,
        Optional<Boolean> fondoNoAlcanzo,
        Optional<UUID> participanteId) {

    /** Sin el campo de D34 ({@code fondoNoAlcanzo}): el productor anterior; un recargo va al fondo del grupo. */
    public AporteCobrado(
            UUID eventoId,
            UUID correlationId,
            UUID pagoId,
            UUID obligacionId,
            UUID grupoId,
            UUID usuarioId,
            Dinero monto,
            String canal,
            Optional<String> tipo) {
        this(
                eventoId,
                correlationId,
                pagoId,
                obligacionId,
                grupoId,
                usuarioId,
                monto,
                canal,
                tipo,
                Optional.empty(),
                Optional.empty());
    }

    /** Con que queda enlazada su transaccion en el libro. */
    Vinculos vinculos(UUID asientoId) {
        return new Vinculos(Optional.of(grupoId), Optional.of(asientoId), Optional.empty(), participanteId);
    }
}
