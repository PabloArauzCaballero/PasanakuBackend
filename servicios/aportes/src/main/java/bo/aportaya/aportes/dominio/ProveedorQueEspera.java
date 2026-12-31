package bo.aportaya.aportes.dominio;

import java.time.OffsetDateTime;
import java.util.UUID;

/** Un proveedor de pago que espera a la segunda persona. Sin {@code referencia_credenciales}: quien aprueba no la necesita. */
public record ProveedorQueEspera(
        UUID id,
        String codigo,
        String nombre,
        String tipo,
        String urlBase,
        String comisionFija,
        String comisionPorcentual,
        boolean soportaWebhook,
        boolean soportaConsultaEstado,
        int prioridad,
        UUID solicitadoPor,
        OffsetDateTime solicitadoEn,
        String motivo) {}
