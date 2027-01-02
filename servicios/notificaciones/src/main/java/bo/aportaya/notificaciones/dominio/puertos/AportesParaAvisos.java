package bo.aportaya.notificaciones.dominio.puertos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * D-16: las obligaciones de aporte que todavía se deben se le PREGUNTAN a {@code aportes}, su dueño. No hay evento
 * «cuota generada» en el catálogo: el recordatorio lo programa un trabajo que lee esta consulta.
 *
 * <p>Contrato propuesto: {@code contratos/pactos/aportes-notificaciones-obligaciones-consulta.json}
 * ({@code GET /aportes/obligaciones/abiertas-por-vencimiento} con la credencial {@code SERVICIO_NOTIFICACIONES}).
 */
public interface AportesParaAvisos {

    /**
     * Las abiertas (PENDIENTE, PROGRAMADO, PAGADO_PARCIAL, VENCIDO, EN_MORA) cuyo vencimiento cae en {@code [desde,
     * hasta]}, ordenadas por (vencimiento, id), de a {@code limite}.
     *
     * @param despuesDe cursor de la página anterior; {@code null} para la primera
     * @throws DuenoNoDisponible si aportes no contesta
     * @throws RespuestaFueraDeContrato si contesta algo que no cumple el pacto
     */
    Pagina abiertas(LocalDate desde, LocalDate hasta, Cursor despuesDe, int limite, UUID correlacion);

    /** @param saldoPendiente lo que falta pagar, con su moneda (regla 91.1.2); nunca negativo */
    record Obligacion(
            UUID obligacionId,
            UUID grupoId,
            UUID participanteId,
            BigDecimal saldoPendiente,
            String moneda,
            LocalDate fechaLimitePago) {}

    record Cursor(LocalDate vencimiento, UUID id) {}

    /**
     * @param siguiente {@code null} en la última página
     * @param ilegibles cuotas de la página que no cumplen el pacto: se cuentan y no se avisan; las demás siguen
     */
    record Pagina(List<Obligacion> obligaciones, Cursor siguiente, int ilegibles) {
        public Pagina {
            obligaciones = List.copyOf(obligaciones);
        }

        public Pagina(List<Obligacion> obligaciones, Cursor siguiente) {
            this(obligaciones, siguiente, 0);
        }
    }
}
