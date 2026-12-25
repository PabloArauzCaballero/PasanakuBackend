package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.aplicacion.ApoyoDeUsuariosDelSocio.Usuario;
import bo.aportaya.publicidad.socios.aplicacion.AsignacionDeAcceso;
import bo.aportaya.publicidad.socios.aplicacion.CU145UsuariosDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Persona;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio.MiSocio;
import bo.aportaya.publicidad.web.generado.modelo.AccesoDeUsuario;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeMisSocios;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeUsuariosDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PermisoDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.PermisosDeDinero;
import bo.aportaya.publicidad.web.generado.modelo.PersonaSinRol;
import bo.aportaya.publicidad.web.generado.modelo.PlantillaDeAcceso;
import bo.aportaya.publicidad.web.generado.modelo.Representacion;
import bo.aportaya.publicidad.web.generado.modelo.RolDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.UsuarioDelSocio;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * CU-145 · del caso de uso al contrato. Respuesta minima: del usuario, su nombre de pila e inicial y el correo
 * enmascarado que da identidad (publicidad no los guarda); si identidad no respondio, el acceso va SIN_DATO.
 */
public final class MapeoDeUsuarios {

    private MapeoDeUsuarios() {}

    public static UsuarioDelSocio usuario(Usuario u) {
        var v = u.vinculo();
        AccesoDelSocio a = v.acceso();
        return new UsuarioDelSocio(
                        v.id(),
                        v.usuarioId(),
                        u.persona().map(Persona::nombreCorto).orElse(MapeoDeExpedientes.NOMBRE_NO_DISPONIBLE),
                        rol(a),
                        UsuarioDelSocio.EstadoEnum.fromValue(v.estado()),
                        v.creadoEn())
                .correoEnmascarado(u.persona().map(Persona::correoEnmascarado).orElse(null))
                .plantilla(plantilla(a))
                .permisos(permisos(a))
                .todasLasSucursales(a.todasLasSucursales())
                .sucursales(sucursales(a))
                .version(v.version())
                .esMio(u.esMio())
                .acceso(acceso(u))
                .invitacionEnviada(u.enviada().orElse(null));
    }

    private static AccesoDeUsuario acceso(Usuario u) {
        return u.persona()
                .map(p -> new AccesoDeUsuario(
                                AccesoDeUsuario.EstadoEnum.fromValue(p.acceso().name()))
                        .invitacionVenceEn(p.invitacionVenceEn()))
                .orElseGet(() -> new AccesoDeUsuario(AccesoDeUsuario.EstadoEnum.SIN_DATO));
    }

    public static ListaDeUsuariosDelSocio lista(List<Usuario> us) {
        return new ListaDeUsuariosDelSocio(us.stream()
                        .filter(u -> u.vinculo().acceso() != null)
                        .map(MapeoDeUsuarios::usuario)
                        .toList())
                .sinRol(us.stream()
                        .filter(u -> u.vinculo().acceso() == null)
                        .map(MapeoDeUsuarios::sinRol)
                        .toList());
    }

    private static PersonaSinRol sinRol(Usuario u) {
        return new PersonaSinRol(
                        u.vinculo().id(),
                        u.persona().map(Persona::nombreCorto).orElse(MapeoDeExpedientes.NOMBRE_NO_DISPONIBLE),
                        u.vinculo().creadoEn(),
                        u.vinculo().version())
                .correoEnmascarado(u.persona().map(Persona::correoEnmascarado).orElse(null));
    }

    public static ListaDeMisSocios misSocios(List<MiSocio> ms) {
        return new ListaDeMisSocios(ms.stream()
                .map(m -> new bo.aportaya.publicidad.web.generado.modelo.MiSocio(
                                m.socioId(),
                                m.razonSocial(),
                                bo.aportaya.publicidad.web.generado.modelo.MiSocio.EstadoEnum.fromValue(m.estado()),
                                rol(m.acceso()))
                        .logoUrl(m.logoUrl() == null ? null : java.net.URI.create(m.logoUrl()))
                        .plantilla(plantilla(m.acceso()))
                        .permisos(permisos(m.acceso()))
                        .todasLasSucursales(m.acceso().todasLasSucursales())
                        .sucursales(sucursales(m.acceso())))
                .toList());
    }

    public static PermisosDeDinero permisosDeDinero(CU145UsuariosDelSocio.Representacion r) {
        return new PermisosDeDinero(
                r.socioId(),
                r.usuarioId(),
                r.todasLasSucursales(),
                r.sucursalesPermitidas(),
                r.permisosDeDinero().stream()
                        .sorted()
                        .map(p -> PermisoDelSocio.fromValue(p.name()))
                        .toList(),
                PermisosDeDinero.EstadoSocioEnum.fromValue(r.estadoSocio()),
                r.frenado());
    }

    public static Representacion representacion(CU145UsuariosDelSocio.Representacion r) {
        return new Representacion(
                r.socioId(),
                r.usuarioId(),
                RolDelSocio.fromValue(r.rol()),
                Representacion.EstadoSocioEnum.fromValue(r.estadoSocio()));
    }

    /** {@code todas} nulo es «todas»: el valor por omision del contrato. */
    public static AsignacionDeAcceso asignacion(
            PlantillaDeAcceso rol, Set<PermisoDelSocio> permisos, Boolean todas, Set<UUID> sucursales) {
        return new AsignacionDeAcceso(
                rol.getValue(),
                permisos == null
                        ? List.of()
                        : permisos.stream()
                                .map(p -> bo.aportaya.publicidad.socios.dominio.PermisoDelSocio.valueOf(p.getValue()))
                                .toList(),
                todas == null || todas,
                sucursales == null ? Set.of() : Set.copyOf(sucursales));
    }

    /**
     * El rol de 1.4.0 para quien todavia no lee {@code permisos}: el de la plantilla o, a medida, uno que no muestra de
     * mas (sin nada de ventas ni productos, ATENCION).
     */
    private static RolDelSocio rol(AccesoDelSocio a) {
        return switch (a.rol()) {
            case ADMIN, OPERADOR -> RolDelSocio.ADMIN;
            case VENTAS -> RolDelSocio.VENTAS;
            case ATENCION -> RolDelSocio.ATENCION;
            case A_MEDIDA ->
                a.permisos()
                                .containsAll(Set.of(
                                        bo.aportaya.publicidad.socios.dominio.PermisoDelSocio.PRODUCTOS_VER,
                                        bo.aportaya.publicidad.socios.dominio.PermisoDelSocio.VENTAS_VER))
                        ? RolDelSocio.VENTAS
                        : RolDelSocio.ATENCION;
        };
    }

    private static PlantillaDeAcceso plantilla(AccesoDelSocio a) {
        return PlantillaDeAcceso.fromValue(a.rol().name());
    }

    private static List<PermisoDelSocio> permisos(AccesoDelSocio a) {
        return a.permisos().stream()
                .sorted()
                .map(p -> PermisoDelSocio.fromValue(p.name()))
                .toList();
    }

    private static List<UUID> sucursales(AccesoDelSocio a) {
        return a.sucursales().stream().sorted().toList();
    }
}
