package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.PedidoDeEdicion;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Solicitud;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio.FilaDeRol;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio.FilaDeSolicitud;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** La propuesta de una solicitud a cuatro ojos como se guarda en {@code solicitud_cambio_rol.propuesta} (JSON). */
final class PropuestaDeRol {

    private static final ObjectMapper JSON = new ObjectMapper();

    private PropuestaDeRol() {}

    static String serializar(String codigo, String nombre, String descripcion, Set<String> permisos) {
        return serializar(codigo, nombre, descripcion, permisos, Map.of());
    }

    /** La de una edicion: ademas del rol, quienes lo tienen al pedirla. Son los que reciben lo que se suma. */
    static String deEdicion(String codigo, PedidoDeEdicion p, List<UUID> titulares) {
        var ids = titulares.stream().map(UUID::toString).sorted().toList();
        return serializar(codigo, p.nombre(), p.descripcion(), p.permisos(), Map.of("titulares", ids));
    }

    /** La de una asignacion: ademas del rol tal como se vio al pedirla, a quien, hasta cuando y por que. */
    static String serializar(
            String codigo, String nombre, String descripcion, Set<String> permisos, AsignacionPedida asignacion) {
        Map<String, Object> extra = new LinkedHashMap<>();
        extra.put("usuarioId", asignacion.usuarioId().toString());
        extra.put("ambito", asignacion.ambito());
        asignacion.vigenteHasta().ifPresent(hasta -> extra.put("vigenteHasta", hasta.toString()));
        extra.put("justificacion", asignacion.justificacion());
        return serializar(codigo, nombre, descripcion, permisos, extra);
    }

    /** La de quitar un rol, o de revisar una suspension: a quien. */
    static String deQuita(FilaDeRol rol, Set<String> permisos, UUID afectado) {
        return serializar(
                rol.codigo(), rol.nombre(), rol.descripcion(), permisos, Map.of("usuarioId", afectado.toString()));
    }

    private static String serializar(
            String codigo, String nombre, String descripcion, Set<String> permisos, Map<String, Object> extra) {
        Map<String, Object> m = new LinkedHashMap<>(extra);
        m.put("codigo", codigo);
        m.put("nombre", nombre);
        m.put("descripcion", descripcion);
        m.put("permisos", List.copyOf(new TreeSet<>(permisos)));
        try {
            return JSON.writeValueAsString(m);
        } catch (JsonProcessingException imposible) {
            throw new IllegalStateException("La propuesta de rol no se puede serializar", imposible);
        }
    }

    @SuppressWarnings("unchecked")
    static Solicitud leer(FilaDeSolicitud fila) {
        try {
            Map<String, Object> m = JSON.readValue(fila.propuestaJson(), Map.class);
            Set<String> permisos = new TreeSet<>((List<String>) m.get("permisos"));
            return new Solicitud(
                    fila.id(),
                    fila.tipo(),
                    fila.rolId().orElse(null),
                    (String) m.get("codigo"),
                    (String) m.get("nombre"),
                    (String) m.get("descripcion"),
                    permisos,
                    fila.motivo(),
                    fila.propuestaPor(),
                    fila.propuestaEn(),
                    AsignacionesPedidas.TIPO.equals(fila.tipo()) ? Optional.of(asignacionDe(m)) : Optional.empty(),
                    ((List<String>) m.getOrDefault("titulares", List.of()))
                            .stream().map(UUID::fromString).toList(),
                    QuitaDeSuperusuario.esSuya(fila)
                            ? Optional.of(UUID.fromString((String) m.get("usuarioId")))
                            : Optional.empty());
        } catch (JsonProcessingException ilegible) {
            throw new IllegalStateException("La propuesta guardada de la solicitud no se puede leer", ilegible);
        }
    }

    private static AsignacionPedida asignacionDe(Map<String, Object> m) {
        return new AsignacionPedida(
                UUID.fromString((String) m.get("usuarioId")),
                (String) m.get("ambito"),
                Optional.ofNullable((String) m.get("vigenteHasta")).map(OffsetDateTime::parse),
                (String) m.get("justificacion"));
    }
}
