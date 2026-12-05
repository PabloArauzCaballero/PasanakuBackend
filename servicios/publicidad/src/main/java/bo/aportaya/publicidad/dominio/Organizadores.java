package bo.aportaya.publicidad.dominio;

import java.util.Objects;
import java.util.UUID;

/**
 * Lo que publicidad necesita saber de un organizador y no es suyo: si esta HABILITADO (CU-110) y quien es su usuario
 * titular (CU-112, R-PUB-05). El dueno es {@code organizador}; se le pregunta por su contrato
 * ({@code consultarEstadoDeOrganizador}), nunca leyendo su base (regla 98.1.1, H4.S5.M3).
 *
 * <p>Tres respuestas: el organizador, «no existe», o «no se pudo saber». La tercera NUNCA se lee como «esta bien»:
 * quien decide con ella, deniega (falla cerrado).
 */
public interface Organizadores {

    Respuesta consultar(UUID organizadorId);

    enum Estado {
        LEIDO,
        INEXISTENTE,
        NO_DISPONIBLE
    }

    record Organizador(UUID organizadorId, UUID usuarioId, String estado) {

        public boolean habilitado() {
            return "HABILITADO".equals(estado);
        }
    }

    /** {@code organizador} solo esta presente con {@link Estado#LEIDO}. */
    record Respuesta(Estado estado, Organizador organizador) {

        public Respuesta {
            Objects.requireNonNull(estado, "estado");
            if ((estado == Estado.LEIDO) != (organizador != null)) {
                throw new IllegalArgumentException("Solo una respuesta LEIDA trae organizador");
            }
        }

        public static Respuesta leido(Organizador organizador) {
            return new Respuesta(Estado.LEIDO, organizador);
        }

        public static Respuesta inexistente() {
            return new Respuesta(Estado.INEXISTENTE, null);
        }

        public static Respuesta noDisponible() {
            return new Respuesta(Estado.NO_DISPONIBLE, null);
        }
    }
}
