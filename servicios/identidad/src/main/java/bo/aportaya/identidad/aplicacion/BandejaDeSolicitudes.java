package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Solicitud;
import bo.aportaya.identidad.aplicacion.SolicitudPendiente.Persona;
import bo.aportaya.identidad.dominio.ReglasDeRolPersonalizado;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.NombresDeUsuariosInternosRepositorio;
import bo.aportaya.identidad.infraestructura.NombresDeUsuariosInternosRepositorio.Nombre;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.identidad.infraestructura.SuperusuariosRepositorio;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/** Las solicitudes que esperan a una segunda persona, con lo que hace falta ver para decidir (ADR-095). */
final class BandejaDeSolicitudes {

    private static final int FILAS = 100;

    private final RolesPersonalizadosRepositorio roles;
    private final AccesosRepositorio accesos;
    private final SuperusuariosRepositorio superusuarios = new SuperusuariosRepositorio();
    private final NombresDeUsuariosInternosRepositorio nombres = new NombresDeUsuariosInternosRepositorio();

    BandejaDeSolicitudes(RolesPersonalizadosRepositorio roles, AccesosRepositorio accesos) {
        this.roles = roles;
        this.accesos = accesos;
    }

    List<SolicitudPendiente> listar(DSLContext dsl, OffsetDateTime ahora) {
        List<Solicitud> solicitudes = roles.solicitudesPendientes(dsl, FILAS).stream()
                .map(PropuestaDeRol::leer)
                .toList();
        Set<UUID> personas = new HashSet<>();
        Set<UUID> deQuitas = new HashSet<>();
        solicitudes.forEach(s -> {
            personas.add(s.propuestaPor());
            personas.addAll(recibirian(s));
            s.afectado().ifPresent(id -> deQuitas.addAll(List.of(id, s.propuestaPor())));
        });
        Map<UUID, Nombre> conocidos = nombres.activos(dsl, personas);
        Map<UUID, Nombre> suspendidos = nombres.enCualquierEstado(dsl, deQuitas);
        return solicitudes.stream()
                .map(s -> new SolicitudPendiente(
                        s,
                        persona(s.propuestaPor(), s.afectado().isPresent() ? suspendidos : conocidos),
                        recibirian(s).stream().map(id -> persona(id, conocidos)).toList(),
                        deRiesgo(dsl, s),
                        s.propuestaEn().plus(ReglasDeRolPersonalizado.VIGENCIA_DE_LA_SOLICITUD),
                        s.afectado().map(id -> persona(id, suspendidos)),
                        s.afectado()
                                .filter(id -> superusuarios.otrosQuePuedenEntrar(dsl, id, ahora) == 0)
                                .isPresent()))
                .toList();
    }

    private static List<UUID> recibirian(Solicitud s) {
        return s.asignacion().map(a -> List.of(a.usuarioId())).orElse(s.titulares());
    }

    private Set<String> deRiesgo(DSLContext dsl, Solicitud s) {
        if (s.afectado().isPresent()) return Set.of(); // Nadie recibe permisos: se le quitan a alguien.
        Set<String> nuevos = "EDITAR".equals(s.tipo())
                ? ReglasDeGobiernoDeRoles.diferencia(s.permisos(), accesos.permisosDelRol(dsl, s.rolId()))
                : s.permisos();
        return ReglasDeRolPersonalizado.deRiesgoAlto(nuevos, roles.riesgoDe(dsl, nuevos));
    }

    private static Persona persona(UUID id, Map<UUID, Nombre> conocidos) {
        Nombre n = conocidos.get(id);
        return new Persona(id, n == null ? null : ConsultarMiPerfil.nombreCompleto(n.nombres(), n.apellidos()));
    }
}
