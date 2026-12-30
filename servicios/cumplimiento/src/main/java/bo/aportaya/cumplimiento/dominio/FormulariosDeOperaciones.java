package bo.aportaya.cumplimiento.dominio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

/** CU-41 y CU-42 · lo que Cumplimiento lee: los formularios generados y lo que el control encuentra incompleto. */
public interface FormulariosDeOperaciones {

    record Formulario(
            UUID id,
            UUID titularId,
            String titularEnmascarado,
            UUID transaccionId,
            String formulario,
            String inciso,
            String concepto,
            String baseNormativa,
            boolean acumulada,
            BigDecimal monto,
            String moneda,
            BigDecimal montoUsd,
            BigDecimal acumuladoUsd,
            BigDecimal umbralUsd,
            String periodo,
            OffsetDateTime fechaOperacion,
            OffsetDateTime registradaEn,
            String declaracion) {}

    /** Las dos medidas de una operacion cuya cotizacion se corrigio (R-UIF-23). El titular sale solo para el rastro. */
    record Corregida(
            UUID transaccionId,
            UUID titularId,
            LocalDate fecha,
            BigDecimal antesUsd,
            BigDecimal ahoraUsd,
            BigDecimal cambioAntes,
            BigDecimal cambioAhora,
            OffsetDateTime medidaAntesEn,
            OffsetDateTime corregidaEn,
            int total) {}

    /** Un formulario ya generado y lo que da con la medida corregida. */
    record MedidoDeNuevo(
            UUID registroId,
            UUID titularId,
            String formulario,
            String periodo,
            BigDecimal antesUsd,
            BigDecimal ahoraUsd,
            BigDecimal umbralUsd,
            boolean alcanza,
            OffsetDateTime medidoEn,
            int total) {}

    /** Cuantas operaciones de ese dia esperan una cotizacion. */
    record DiaSinCotizacion(LocalDate fecha, int cuantas) {}

    record SinFormulario(UUID transaccionId, String formulario, LocalDate fecha, int total) {}

    record SinMedir(
            UUID transaccionId, String estado, String moneda, LocalDate fecha, OffsetDateTime recibidaEn, int total) {}

    /** De un mes ya reportado y en ningun reporte (R-UIF-24). */
    public record FueraDeReporte(
            UUID registroId,
            String formulario,
            String periodo,
            OffsetDateTime registradaEn,
            OffsetDateTime reporteGeneradoEn,
            int total) {}
}
