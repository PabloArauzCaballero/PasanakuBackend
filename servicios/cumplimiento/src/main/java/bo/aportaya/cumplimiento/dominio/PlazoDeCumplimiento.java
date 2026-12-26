package bo.aportaya.cumplimiento.dominio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Algo que Cumplimiento tiene que hacer con fecha (R-UIF-24). No dice de quien es.
 *
 * @param venceEn el primer instante en que ya esta vencido; vacio si el plazo no esta definido
 * @param venceEl el ultimo dia para hacerlo, en Bolivia
 */
public record PlazoDeCumplimiento(
        Tipo tipo,
        UUID referenciaId,
        Optional<String> referencia,
        Optional<OffsetDateTime> venceEn,
        Optional<LocalDate> venceEl,
        Situacion situacion) {

    public enum Tipo {
        REVISION_CONOCIMIENTO,
        RECLAMO,
        OFICIO,
        REPORTE,
        CONTINUIDAD,
        ALERTA_SIN_ANALISTA
    }

    public enum Situacion {
        VENCIDO,
        POR_VENCER,
        SIN_PLAZO
    }

    /** Desde donde sigue la pagina. Lo que no tiene plazo definido va al final: su lugar es {@link #SIN_FECHA}. */
    public record Cursor(OffsetDateTime venceEn, UUID id) {

        private static final OffsetDateTime SIN_FECHA = OffsetDateTime.parse("9999-12-31T00:00:00Z");

        public static Cursor despuesDe(PlazoDeCumplimiento ultimo) {
            return new Cursor(ultimo.venceEn().orElse(SIN_FECHA), ultimo.referenciaId());
        }
    }
}
