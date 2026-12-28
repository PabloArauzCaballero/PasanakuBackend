package bo.aportaya.cumplimiento.dominio;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Lo que {@code tarifas} sabe de una devolucion de comision (CU-33), preguntado antes de cerrar un reclamo a favor (R-CON-10).
 * {@link Estado#NO_DISPONIBLE} nunca se lee como «esta bien» ni como «no existe»: el reclamo queda abierto y se vuelve a probar.
 */
public interface DevolucionDelReclamo {

    Respuesta ver(UUID devolucionId);

    enum Estado {
        HALLADA,
        INEXISTENTE,
        NO_DISPONIBLE
    }

    /** {@code devolucion} solo esta presente con {@link Estado#HALLADA}. */
    record Respuesta(Estado estado, Devolucion devolucion) {

        public Respuesta {
            if ((estado == Estado.HALLADA) != (devolucion != null)) {
                throw new IllegalArgumentException("Solo una respuesta HALLADA trae la devolucion");
            }
        }

        public static Respuesta hallada(Devolucion devolucion) {
            return new Respuesta(Estado.HALLADA, devolucion);
        }

        public static Respuesta inexistente() {
            return new Respuesta(Estado.INEXISTENTE, null);
        }

        public static Respuesta noDisponible() {
            return new Respuesta(Estado.NO_DISPONIBLE, null);
        }
    }

    /** {@code reclamoId} nulo: no nacio de un reclamo. {@code estado} es el de tarifas, sin traducir. */
    record Devolucion(UUID id, UUID reclamoId, UUID usuarioId, BigDecimal monto, String moneda, String estado) {}
}
