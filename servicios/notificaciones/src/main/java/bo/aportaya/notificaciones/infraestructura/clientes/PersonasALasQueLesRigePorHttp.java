package bo.aportaya.notificaciones.infraestructura.clientes;

import bo.aportaya.notificaciones.dominio.puertos.PersonasALasQueLesRige;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * CU-34 · le pregunta a {@code nucleo-financiero} por las personas con billetera activa, por paginas (pacto
 * {@code nucleo-financiero-notificaciones-titulares-activos}). Si no contesta sale {@code DuenoNoDisponible}: nunca se
 * inventa la lista.
 */
public final class PersonasALasQueLesRigePorHttp implements PersonasALasQueLesRige {

    private static final String DESTINO = "nucleo-financiero";

    private final ClienteDelDueno nucleo;

    public PersonasALasQueLesRigePorHttp(ClienteDelDueno nucleo) {
        this.nucleo = nucleo;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Respuesta(List<UUID> titulares, UUID siguiente) {}

    @Override
    public Pagina pagina(UUID tarifarioId, String desde, int limite, UUID correlacion) {
        var respuesta = (desde == null
                        ? nucleo.consultar(
                                "/billetera/titulares-activos?limite={limite}", Respuesta.class, correlacion, limite)
                        : nucleo.consultar(
                                "/billetera/titulares-activos?limite={limite}&despuesDe={desde}",
                                Respuesta.class,
                                correlacion,
                                limite,
                                desde))
                // Un 404 no es «no hay nadie»: con una lista vacia el precio entraria sin avisar.
                .orElseThrow(() -> new RespuestaFueraDeContrato(DESTINO, "la ruta no existe"));
        var titulares = LecturaDelPacto.requerido(respuesta.titulares(), DESTINO, "titulares");
        String siguiente =
                respuesta.siguiente() == null ? null : respuesta.siguiente().toString();
        if (titulares.stream().anyMatch(Objects::isNull)
                || titulares.size() > limite
                || (siguiente != null && (titulares.isEmpty() || siguiente.equals(desde)))) {
            throw new RespuestaFueraDeContrato(DESTINO, "pagina de titulares mal armada");
        }
        return new Pagina(titulares, siguiente);
    }
}
