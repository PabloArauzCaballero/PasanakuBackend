package bo.aportaya.entregas.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Lo que el backoffice lee de una entrega (EJEC10): datos puros, sin comportamiento. Viven en el dominio para que la
 * web los mapee al contrato sin depender de la infraestructura (ArquitecturaTest, ADR-023).
 */
public final class LecturaDeEntrega {

    private LecturaDeEntrega() {}

    /**
     * {@code afectado} (R10-06): el USUARIO a quien pertenece el cobro (titulo cedido o titular del turno), para el rastro
     * de lectura. Nunca viaja al contrato.
     */
    public record Detalle(
            UUID id,
            String estado,
            UUID grupoId,
            UUID periodoId,
            UUID turnoId,
            UUID cupoId,
            UUID beneficiarioId,
            LocalDate fechaProgramada,
            String metodoDesembolso,
            BigDecimal bruto,
            BigDecimal totalDeducciones,
            BigDecimal neto,
            String moneda,
            UUID autorizadaPor,
            OffsetDateTime autorizadaEn,
            UUID ejecutadaPor,
            String fondeoEstado,
            BigDecimal pozo,
            BigDecimal confirmado,
            BigDecimal cubiertoMutual,
            BigDecimal pendiente,
            UUID fondeadaPor,
            OffsetDateTime fondeadaEn,
            UUID ordenId,
            String ordenEstado,
            BigDecimal ordenMonto,
            OffsetDateTime ordenCreadaEn,
            UUID afectado) {}

    public record Deduccion(
            String tipo, String descripcion, BigDecimal monto, boolean esObligatoria, UUID referenciaOrigenId) {}

    public record Fila(
            UUID id,
            String estado,
            UUID grupoId,
            UUID periodoId,
            UUID turnoId,
            UUID beneficiarioId,
            BigDecimal bruto,
            BigDecimal neto,
            String moneda,
            LocalDate fechaProgramada,
            UUID autorizadaPor,
            boolean conOrdenViva,
            UUID afectado) {}

    /** B-34 · la entrega del beneficiario, vista por el mismo: importes, fechas y estado; nada de terceros. */
    public record MiEntrega(
            UUID id,
            String estado,
            UUID turnoId,
            LocalDate fechaProgramada,
            OffsetDateTime fechaEntrega,
            BigDecimal bruto,
            BigDecimal totalDeducciones,
            BigDecimal neto,
            String moneda,
            UUID cuentaRechazada) {}
    // cuentaRechazada: la cuenta del ULTIMO envio si el banco lo rechazo; null si no hubo rechazo o salio otro despues.

    /** B-34 · la cuenta destino del beneficiario, solo enmascarada. */
    public record MiCuenta(
            UUID id,
            String numeroEnmascarado,
            String entidadFinanciera,
            String estado,
            String moneda,
            OffsetDateTime bloqueadaHasta) {}
}
