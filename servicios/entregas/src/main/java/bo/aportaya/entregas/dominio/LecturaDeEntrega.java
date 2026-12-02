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
            BigDecimal cubiertoEmpresa,
            BigDecimal pendiente,
            UUID fondeadaPor,
            OffsetDateTime fondeadaEn,
            UUID ordenId,
            String ordenEstado,
            BigDecimal ordenMonto,
            OffsetDateTime ordenCreadaEn) {}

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
            boolean conOrdenViva) {}
}
