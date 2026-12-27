package bo.aportaya.notificaciones.infraestructura.clientes;

import bo.aportaya.notificaciones.dominio.puertos.PermisosVigentes;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.UUID;

/** {@code GET /identidad/permisos-vigentes/comprobacion} con la credencial de servicio de notificaciones. */
public final class PermisosVigentesPorHttp implements PermisosVigentes {

    static final String RUTA = "/identidad/permisos-vigentes/comprobacion?usuario={usuario}&alguno={alguno}";
    private static final String DESTINO = "identidad";

    private final ClienteDelDueno identidad;

    public PermisosVigentesPorHttp(ClienteDelDueno identidad) {
        this.identidad = identidad;
    }

    @Override
    public boolean tieneAlguno(UUID persona, List<String> permisos, UUID correlacion) {
        if (permisos.isEmpty()) {
            return false;
        }
        var respuesta = identidad
                .consultar(RUTA, Respuesta.class, correlacion, persona, String.join(",", permisos))
                .orElseThrow(() -> new RespuestaFueraDeContrato(DESTINO, "respondio 404"));
        return LecturaDelPacto.requerido(respuesta.vigente(), DESTINO, "vigente");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Respuesta(Boolean vigente) {}
}
