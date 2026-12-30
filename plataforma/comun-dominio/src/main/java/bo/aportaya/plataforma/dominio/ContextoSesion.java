package bo.aportaya.plataforma.dominio;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Quien esta operando. Sin esto no hay consulta.
 *
 * <p>La ausencia de contexto es un defecto, no un caso: no se «asume el usuario del
 * sistema». Un trabajo programado o un consumidor de Kafka usan {@link #deSistema},
 * que es un rol con sus propias politicas de fila, no una excepcion a las politicas.
 *
 * @param sesion la sesion firmada en el token (reclamo {@code sesion_id}); nula en los procesos y en un token sin ella.
 */
public record ContextoSesion(UUID usuarioId, String rol, Traza traza, String dispositivo, UUID sesion) {

    /** El rol de los trabajos y los consumidores. Tiene politicas, no privilegios. */
    public static final String ROL_SISTEMA = "sistema";

    public ContextoSesion {
        Objects.requireNonNull(usuarioId, "usuarioId");
        Objects.requireNonNull(traza, "traza");
        if (rol == null || rol.isBlank()) {
            throw new SinContextoDeSesion("sin rol");
        }
    }

    /** Sin sesion: un proceso, o quien no la necesita. */
    public ContextoSesion(UUID usuarioId, String rol, Traza traza, String dispositivo) {
        this(usuarioId, rol, traza, dispositivo, null);
    }

    public static ContextoSesion de(UUID usuarioId, String rol, Traza traza) {
        return new ContextoSesion(usuarioId, rol, traza, null);
    }

    public static ContextoSesion deSistema(UUID procesoId, Traza traza) {
        return new ContextoSesion(procesoId, ROL_SISTEMA, traza, null);
    }

    /**
     * El mismo actor y la misma traza con el rol de sistema (F1.L4.M08).
     *
     * <p>Las politicas de fila dejan al titular LEER su KYC, sus factores, sus tokens y sus aceptaciones, pero no escribirlos:
     * esa escritura la hace el servicio como sistema, DESPUES de validar quien es el actor. El actor sigue en
     * {@link #usuarioId()}; solo cambia el rol con el que la base lo ve.
     */
    public ContextoSesion comoSistema() {
        return new ContextoSesion(usuarioId, ROL_SISTEMA, traza, dispositivo, sesion);
    }

    public boolean esSistema() {
        return ROL_SISTEMA.equals(rol);
    }

    public Optional<String> dispositivoUsado() {
        return Optional.ofNullable(dispositivo);
    }
}
