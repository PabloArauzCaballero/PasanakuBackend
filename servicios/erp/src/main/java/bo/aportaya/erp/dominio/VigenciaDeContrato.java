package bo.aportaya.erp.dominio;

import java.time.LocalDate;

/** En que situacion esta un contrato hoy. El dia en que termina todavia rige. */
public enum VigenciaDeContrato {
    VENCIDO,
    POR_VENCER,
    VIGENTE,
    FUTURO,
    REEMPLAZADO;

    public static VigenciaDeContrato de(
            LocalDate inicio, LocalDate fin, boolean reemplazado, LocalDate hoy, int diasDeAviso) {
        if (reemplazado) {
            return REEMPLAZADO;
        }
        if (fin.isBefore(hoy)) {
            return VENCIDO;
        }
        if (!fin.isAfter(hoy.plusDays(diasDeAviso))) {
            return POR_VENCER;
        }
        return inicio.isAfter(hoy) ? FUTURO : VIGENTE;
    }
}
