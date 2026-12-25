package bo.aportaya.cumplimiento.dominio;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Lo que CU-40 necesita saber de la billetera y no es de este servicio: el nivel de diligencia de la cuenta y lo ya
 * consumido de cada limite en su ventana vigente. El dueno es {@code nucleo-financiero}; se le pregunta por su
 * contrato ({@code consultarConsumoDeLimites}), nunca leyendo su base (regla 98.1.1, H4.S5.M2).
 *
 * <p>Tres respuestas y ninguna mas: la lectura, la cuenta que no existe, o «no se pudo saber». La tercera NUNCA se
 * lee como «no consumio nada»: quien evalua limites de dinero con ella deniega (falla cerrado).
 */
public interface ConsumoDeLimites {

    Respuesta de(UUID cuentaBilleteraId);

    enum Estado {
        LEIDA,
        CUENTA_INEXISTENTE,
        NO_DISPONIBLE
    }

    /** {@code lectura} solo esta presente con {@link Estado#LEIDA}. */
    record Respuesta(Estado estado, Lectura lectura) {

        public Respuesta {
            Objects.requireNonNull(estado, "estado");
            if ((estado == Estado.LEIDA) != (lectura != null)) {
                throw new IllegalArgumentException("Solo una respuesta LEIDA trae lectura");
            }
        }

        public static Respuesta leida(Lectura lectura) {
            return new Respuesta(Estado.LEIDA, lectura);
        }

        public static Respuesta inexistente() {
            return new Respuesta(Estado.CUENTA_INEXISTENTE, null);
        }

        public static Respuesta noDisponible() {
            return new Respuesta(Estado.NO_DISPONIBLE, null);
        }
    }

    record Lectura(UUID cuentaId, String nivelDebidaDiligencia, List<Consumo> consumos) {

        public Lectura {
            consumos = List.copyOf(consumos);
        }
    }

    /** Lo acumulado de un limite en su ventana vigente, en la moneda de la cuenta. Nunca negativo. */
    record Consumo(UUID limiteId, BigDecimal montoAcumulado, String moneda, int cantidadAcumulada) {}
}
