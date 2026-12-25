package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.UUID;

/** Lo que {@code aportes.reembolso_ejecutado} trae, ya con tipos: el borde con Kafka valida y convierte. */
public record ReembolsoEjecutado(
        UUID eventoId,
        UUID correlationId,
        UUID reembolsoId,
        UUID pagoId,
        UUID obligacionId,
        UUID grupoId,
        Dinero monto,
        String canal) {}
