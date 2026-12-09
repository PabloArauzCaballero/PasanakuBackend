package bo.aportaya.cumplimiento.dominio;

import java.util.UUID;

/**
 * R-SEG-04 · quien aprueba un reporte regulatorio no puede ser quien lo genero.
 *
 * <p>Politica pura y que falla cerrado: {@code generado_por} admite NULL en la base, y comparar con
 * {@code aprobadoPor.equals(null)} da falso, o sea "segregado". Un reporte sin generador conocido no
 * demuestra segregacion alguna, asi que no se puede aprobar (regla 90.1.2): la separacion de funciones
 * se prueba, no se supone.
 */
public final class SegregacionDelReporte {

    public enum Resultado {
        PERMITIDA,
        APROBADOR_ES_EL_GENERADOR,
        GENERADOR_DESCONOCIDO,
        APROBADOR_DESCONOCIDO
    }

    private SegregacionDelReporte() {}

    public static Resultado evaluar(UUID generadoPor, UUID aprobadoPor) {
        if (aprobadoPor == null) {
            return Resultado.APROBADOR_DESCONOCIDO;
        }
        if (generadoPor == null) {
            return Resultado.GENERADOR_DESCONOCIDO;
        }
        return aprobadoPor.equals(generadoPor) ? Resultado.APROBADOR_ES_EL_GENERADOR : Resultado.PERMITIDA;
    }
}
