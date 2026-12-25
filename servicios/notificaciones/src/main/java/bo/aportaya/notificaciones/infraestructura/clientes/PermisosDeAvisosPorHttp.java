package bo.aportaya.notificaciones.infraestructura.clientes;

import bo.aportaya.notificaciones.dominio.puertos.PermisosDeAvisosComerciales;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** {@code GET /identidad/permiso-de-avisos/vigentes} con la credencial de servicio de notificaciones. */
public final class PermisosDeAvisosPorHttp implements PermisosDeAvisosComerciales {

    static final String RUTA = "/identidad/permiso-de-avisos/vigentes?usuarios={usuarios}";
    private static final String DESTINO = "identidad";

    private final ClienteDelDueno identidad;

    public PermisosDeAvisosPorHttp(ClienteDelDueno identidad) {
        this.identidad = identidad;
    }

    @Override
    public Set<UUID> vigentes(Set<UUID> personas, UUID correlacion) {
        if (personas.isEmpty()) {
            return Set.of();
        }
        String ids = personas.stream().map(UUID::toString).sorted().collect(Collectors.joining(","));
        var respuesta = identidad
                .consultar(RUTA, Respuesta.class, correlacion, ids)
                .orElseThrow(() -> new RespuestaFueraDeContrato(DESTINO, "respondio 404"));
        var permiten = Set.copyOf(LecturaDelPacto.requerido(respuesta.vigentes(), DESTINO, "vigentes"));
        if (!personas.containsAll(permiten)) {
            throw new RespuestaFueraDeContrato(DESTINO, "contesto por personas que no se preguntaron");
        }
        return permiten;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Respuesta(List<UUID> vigentes) {}
}
