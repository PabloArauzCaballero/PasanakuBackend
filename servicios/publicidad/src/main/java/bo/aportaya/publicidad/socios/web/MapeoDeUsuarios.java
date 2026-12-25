package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.aplicacion.CU145UsuariosDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio.MiSocio;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeMisSocios;
import bo.aportaya.publicidad.web.generado.modelo.ListaDeUsuariosDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.Representacion;
import bo.aportaya.publicidad.web.generado.modelo.RolDelSocio;
import bo.aportaya.publicidad.web.generado.modelo.UsuarioDelSocio;
import java.util.List;
import java.util.Optional;

/**
 * CU-145 · del caso de uso al contrato. Respuesta minima: del usuario, su id, su rol y un nombre; el correo no se guarda
 * en publicidad, asi que {@code correoEnmascarado} va null. El nombre: el de pila e inicial que dio quien invito, en la
 * respuesta de la invitacion; en la lista, {@link MapeoDeExpedientes#NOMBRE_NO_DISPONIBLE} (brecha L1-B9).
 */
public final class MapeoDeUsuarios {

    private MapeoDeUsuarios() {}

    public static UsuarioDelSocio usuario(VinculoDelSocio v, Optional<String> nombre) {
        return new UsuarioDelSocio(
                v.id(),
                v.usuarioId(),
                nombre.orElse(MapeoDeExpedientes.NOMBRE_NO_DISPONIBLE),
                RolDelSocio.fromValue(v.rol()),
                UsuarioDelSocio.EstadoEnum.fromValue(v.estado()),
                v.creadoEn());
    }

    public static UsuarioDelSocio usuario(CU145UsuariosDelSocio.Usuario u) {
        return usuario(u.vinculo(), u.nombre());
    }

    public static ListaDeUsuariosDelSocio lista(List<VinculoDelSocio> vs) {
        return new ListaDeUsuariosDelSocio(
                vs.stream().map(v -> usuario(v, Optional.empty())).toList());
    }

    public static ListaDeMisSocios misSocios(List<MiSocio> ms) {
        return new ListaDeMisSocios(ms.stream()
                .map(m -> new bo.aportaya.publicidad.web.generado.modelo.MiSocio(
                                m.socioId(),
                                m.razonSocial(),
                                bo.aportaya.publicidad.web.generado.modelo.MiSocio.EstadoEnum.fromValue(m.estado()),
                                RolDelSocio.fromValue(m.rol()))
                        .logoUrl(m.logoUrl() == null ? null : java.net.URI.create(m.logoUrl())))
                .toList());
    }

    public static Representacion representacion(CU145UsuariosDelSocio.Representacion r) {
        return new Representacion(
                r.socioId(),
                r.usuarioId(),
                RolDelSocio.fromValue(r.rol()),
                Representacion.EstadoSocioEnum.fromValue(r.estadoSocio()));
    }
}
