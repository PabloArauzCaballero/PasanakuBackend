package bo.aportaya.garantia.dominio;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * F3.S3.M1 · la parte de la cuota que va al fondo del grupo (modelo A) y el asiento que el mayor registra.
 *
 * <p>El fondo se calcula hacia abajo al centavo; lo que queda de la cuota es del pozo del grupo. Asi {@code alFondo +
 * alPozo = cuota} siempre: el residuo no se pierde (regla 91.6.5). El asiento del fondo es
 * {@code D CAJA_CUSTODIA_POR_LIQUIDAR / H FONDO_DEL_GRUPO}: dinero de los participantes que vuelve a ellos al cierre,
 * nunca ingreso de la empresa. Cuentas LOGICAS: el mayor las mapea al plan (2.1.03 el fondo).
 */
public record AporteAlFondo(Dinero cuota, Dinero alFondo, Dinero alPozo) {

    public static final String CAJA_CUSTODIA = "CAJA_CUSTODIA_POR_LIQUIDAR";
    public static final String FONDO_DEL_GRUPO = "FONDO_DEL_GRUPO";
    public static final String POZO_DEL_GRUPO = "POZO_DEL_GRUPO";
    public static final String CUENTA_POR_COBRAR_AL_MOROSO = "CUENTA_POR_COBRAR_AL_MOROSO";

    /** Las unicas cuentas que el modelo A toca: todas del grupo o de sus participantes, ninguna de la empresa. */
    public static final Set<String> CUENTAS_DEL_MODELO_A =
            Set.of(CAJA_CUSTODIA, FONDO_DEL_GRUPO, POZO_DEL_GRUPO, CUENTA_POR_COBRAR_AL_MOROSO);

    private static final BigDecimal CIEN = BigDecimal.ONE.scaleByPowerOfTen(2);

    public static AporteAlFondo de(Dinero cuota, BigDecimal porcentaje) {
        if (cuota.esNegativo()) {
            throw new ErrorDeDominio("La cuota no puede ser negativa (regla 91.2.2).");
        }
        if (porcentaje == null || porcentaje.signum() < 0 || porcentaje.compareTo(CIEN) > 0) {
            throw new ErrorDeDominio("El porcentaje del fondo debe estar entre 0 y 100.");
        }
        Dinero alFondo = cuota.por(porcentaje.divide(CIEN), RoundingMode.DOWN);
        return new AporteAlFondo(cuota, alFondo, cuota.menos(alFondo));
    }

    /** {@code D CAJA_CUSTODIA / H FONDO_DEL_GRUPO} por la parte del fondo; vacio si no hay nada que asentar. */
    public List<Map<String, Object>> partidas() {
        return Partidas.dos(CAJA_CUSTODIA, FONDO_DEL_GRUPO, alFondo);
    }

    public Map<String, Object> comoCarga(UUID grupoId, UUID obligacionId) {
        return Map.of(
                "origenTipo", "APORTE_AL_FONDO",
                "origenId", obligacionId.toString(),
                "grupoId", grupoId.toString(),
                "partidas", partidas());
    }
}
