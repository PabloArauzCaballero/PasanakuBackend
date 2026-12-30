package bo.aportaya.identidad.dominio;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * El pedido de ejecutar en {@code identidad} un borrado ya aprobado (CU-07), y lo que contesta. Contrato del diseño de la
 * condicion 248: que se borra, que se conserva y por que esta en {@code docs/operacion/borrado-de-datos-identidad-y-kyc.md}.
 */
public final class BorradoDeDatos {

    /** Quienes pueden negarse; si alguno no contesta, no se borra. */
    public static final Set<String> SERVICIOS_QUE_CONTESTAN = Set.of(
            "aportes",
            "conversaciones",
            "cumplimiento",
            "entregas",
            "erp",
            "garantia",
            "grupos",
            "inversiones",
            "nucleo-financiero",
            "publicidad",
            "tarifas");

    private BorradoDeDatos() {}

    /** La primera corrida solo cuenta. */
    public enum Modo {
        SIMULACION,
        REAL
    }

    public enum Respuesta {
        PUEDE,
        TODAVIA_NO,
        NO_SE_PUEDE
    }

    public enum Estado {
        APAGADO,
        BLOQUEADO,
        SIMULADO,
        HECHO,
        SIN_DATOS
    }

    /** Las dos firmas viajan en el pedido: quien lo propuso y quien lo confirmo. */
    public record Orden(UUID procesoId, UUID usuarioId, UUID propuestoPor, UUID confirmadoPor, Modo modo) {

        public boolean dosPersonas() {
            return propuestoPor != null
                    && confirmadoPor != null
                    && !propuestoPor.equals(confirmadoPor)
                    && !propuestoPor.equals(usuarioId)
                    && !confirmadoPor.equals(usuarioId);
        }
    }

    /**
     * @param motivos por que no se borro: nombres de servicio o de control, nunca datos de la persona
     * @param conteos filas por clase de dato: las que se tocarian (simulacion) o se tocaron
     */
    public record Constancia(Estado estado, List<String> motivos, Map<String, Integer> conteos) {

        public static Constancia sinTocar(Estado estado, List<String> motivos) {
            return new Constancia(estado, motivos, Map.of());
        }
    }
}
