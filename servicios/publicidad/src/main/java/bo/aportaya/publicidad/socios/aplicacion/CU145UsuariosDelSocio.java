package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.RastroDeLectura;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.publicidad.socios.aplicacion.ApoyoDeUsuariosDelSocio.Usuario;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Invitado;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Persona;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio.MiSocio;
import bo.aportaya.publicidad.socios.infraestructura.SucursalesDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-145 · Invitar y administrar a los usuarios del socio (lado publicidad). Organismo: invita llamando a identidad con
 * la MISMA clave FUERA de toda transaccion y recien con su respuesta crea el vinculo (identidad caida → 503 AP-CU145-05,
 * sin vinculo a medias); lista y reenvia. Cambiar y revocar estan en {@link CambiarAccesoDelUsuario}.
 *
 * <p>E7: administrar exige {@code USUARIOS_ADMINISTRAR}, no un nombre de rol. Nadie da un permiso o una sucursal que no
 * tiene, ni toca a quien puede mas (403 AP-CU145-11): asi tampoco escala los propios. Cada cambio lleva la version leida
 * (409 AP-CU145-12). El negocio no se queda sin un ADMIN <b>que ya pueda entrar</b> (409 AP-CU145-04): una invitacion sin
 * abrir no cuenta, porque nadie podria volver a administrar. Todo queda en la bitacora a nombre de quien lo hizo.
 */
@Service
public class CU145UsuariosDelSocio {

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final UsuariosDelSocioRepositorio usuarios;
    private final AccesosDeIdentidad identidad;
    private final SucursalesDelSocio sucursales;
    private final ApoyoDeUsuariosDelSocio apoyo;

    public CU145UsuariosDelSocio(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            UsuariosDelSocioRepositorio usuarios,
            AccesosDeIdentidad identidad,
            SucursalesDelSocio sucursales,
            ApoyoDeUsuariosDelSocio apoyo) {
        this.tx = tx;
        this.roles = roles;
        this.usuarios = usuarios;
        this.identidad = identidad;
        this.sucursales = sucursales;
        this.apoyo = apoyo;
    }

    public Usuario invitar(
            UUID socioId,
            Invitado invitado,
            AsignacionDeAcceso pedido,
            String clave,
            ContextoSesion ctx,
            boolean operador) {
        UUID id = UUID.nameUUIDFromBytes(("representante-socio:" + clave).getBytes(StandardCharsets.UTF_8));
        var previo = tx.comoSistema(ctx, dsl -> {
            AccesoDelSocio quien = apoyo.quienInvita(dsl, socioId, ctx, operador);
            pedido.validar(dsl, socioId, quien, sucursales);
            var p = usuarios.porId(dsl, id);
            if (p.isEmpty()) {
                apoyo.exigirCupo(dsl, socioId); // antes de mandar un correo que despues no serviria
            }
            return p;
        });
        if (previo.isPresent()) {
            if (!previo.get().socioId().equals(socioId)
                    || !pedido.rol().equals(previo.get().rol())) {
                throw new ErrorDeNegocio(CodigoError.de(145, 8), "Esa clave ya identifica otra operacion.");
            }
            return apoyo.conPersona(previo.get(), Optional.empty(), ctx);
        }
        var invitacion = identidad.invitar(invitado, socioId, clave);
        ApoyoDeUsuariosDelSocio.exigirHecha(invitacion);
        UUID usuarioId = invitacion.usuarioId();
        VinculoDelSocio v = vincular(ctx, dsl -> {
            // De nuevo: mientras identidad respondia, a quien invita le pudieron quitar el permiso.
            AccesoDelSocio acceso =
                    pedido.validar(dsl, socioId, apoyo.quienInvita(dsl, socioId, ctx, operador), sucursales);
            var existente = usuarios.deUsuario(dsl, socioId, usuarioId);
            if (existente.isPresent()) {
                if (existente.get().id().equals(id)) {
                    return existente.get(); // la misma operacion
                }
                if (existente.get().activo() && existente.get().rol() != null) {
                    throw yaEsUsuaria();
                }
                apoyo.exigirCupo(dsl, socioId);
                if (usuarios.reactivar(dsl, socioId, usuarioId, acceso) != 1) {
                    throw yaEsUsuaria(); // otra persona la invito en este mismo momento, con el acceso que ella eligio
                }
            } else {
                apoyo.exigirCupo(dsl, socioId);
                if (usuarios.vincular(dsl, id, socioId, usuarioId, acceso, ctx.usuarioId(), apoyo.ahora()) != 1) {
                    return usuarios.porId(dsl, id)
                            .filter(x -> x.usuarioId().equals(usuarioId)
                                    && x.socioId().equals(socioId))
                            .orElseThrow(CU145UsuariosDelSocio::yaEsUsuaria);
                }
            }
            VinculoDelSocio nuevo = usuarios.deUsuario(dsl, socioId, usuarioId).orElseThrow();
            usuarios.fijarAcceso(dsl, nuevo.id(), acceso, ctx.usuarioId(), apoyo.ahora());
            apoyo.anotar(dsl, nuevo.id(), "CREACION", operador, acceso, "CU-145: usuario invitado", ctx);
            return usuarios.porId(dsl, nuevo.id()).orElseThrow();
        });
        return apoyo.conPersona(v, Optional.of(invitacion.enviada()), ctx);
    }

    /** Dos invitaciones a la vez a una persona nueva: entra una y la otra se entera (409), sin mezclar lo pedido. */
    private VinculoDelSocio vincular(ContextoSesion ctx, Function<DSLContext, VinculoDelSocio> alta) {
        try {
            return tx.comoSistema(ctx, alta);
        } catch (RuntimeException falla) {
            if (TransaccionDeSocios.violo(falla, "uq_representante_socio_usuario")) {
                throw yaEsUsuaria();
            }
            throw falla;
        }
    }

    static ErrorDeSocio yaEsUsuaria() {
        return ErrorDeSocio.conflicto("AP-CU145-01", "Esa persona ya es usuaria de este socio.");
    }

    /**
     * D9 (H7.S5.M2 fila 25): cuando el que lista es un OPERADOR del backoffice deja una fila de rastro por persona
     * vinculada (misma transaccion, sin origen no se lee). Si lista el propio administrador del socio no hay lectura de
     * datos de un tercero ajeno al negocio: no se escribe (y la RLS del rastro lo reserva a operadores).
     */
    public List<Usuario> listar(UUID socioId, ContextoSesion ctx, boolean operador, String ipOrigen) {
        List<VinculoDelSocio> vinculos = tx.comoSistema(ctx, dsl -> {
            roles.exigir(dsl, socioId, ctx, operador, PermisoDelSocio.USUARIOS_ADMINISTRAR, "AP-CU145-03");
            List<VinculoDelSocio> todos = new ArrayList<>(usuarios.delSocio(dsl, socioId));
            if (operador) {
                todos.addAll(usuarios.sinRol(dsl, socioId)); // para que les asigne uno; el negocio los reinvita
                // Como sistema: la politica de fila no deja que una persona escriba el rastro de otra (E7, C13).
                Datos.comoSistema(dsl, () -> {
                    todos.stream()
                            .map(VinculoDelSocio::usuarioId)
                            .distinct()
                            .forEach(persona -> RastroDeLectura.registrar(
                                    dsl,
                                    ctx.usuarioId(),
                                    persona,
                                    "FICHA_PARTICIPANTE",
                                    "CU-145: usuarios del socio (PUBLICIDAD_ANUNCIANTES)",
                                    ipOrigen,
                                    apoyo.ahora()));
                    return null;
                });
            }
            return todos;
        });
        // Identidad caida no esconde la lista: se muestra sin nombres ni estado del acceso (regla 98.2.4).
        Map<UUID, Persona> personas =
                identidad
                        .consultar(vinculos.stream()
                                .map(VinculoDelSocio::usuarioId)
                                .toList())
                        .orElse(List.of())
                        .stream()
                        .collect(Collectors.toMap(Persona::usuarioId, Function.identity(), (a, b) -> a));
        return vinculos.stream()
                .map(v -> new Usuario(
                        v,
                        Optional.ofNullable(personas.get(v.usuarioId())),
                        Optional.empty(),
                        v.usuarioId().equals(ctx.usuarioId())))
                .toList();
    }

    /** Un enlace nuevo para quien todavia no activo su acceso; el anterior deja de servir. */
    public Usuario reenviar(UUID socioId, UUID representanteId, String clave, ContextoSesion ctx, boolean operador) {
        VinculoDelSocio v = tx.comoSistema(
                ctx,
                dsl -> apoyo.tocable(dsl, socioId, representanteId, apoyo.administrador(dsl, socioId, ctx, operador)));
        if (!v.activo()) {
            throw ErrorDeSocio.noEncontrado();
        }
        var reenvio = identidad.reenviar(v.usuarioId(), clave);
        if (reenvio.desenlace() == AccesosDeIdentidad.Desenlace.RECHAZADO && reenvio.codigo() == null) {
            throw ErrorDeSocio.noEncontrado();
        }
        ApoyoDeUsuariosDelSocio.exigirHecha(reenvio);
        if (!reenvio.enviada()) {
            throw ErrorDeSocio.conflicto(
                    "AP-CU145-01", "Esa persona ya activo su acceso: entra con su clave y su segundo factor.");
        }
        tx.comoSistema(ctx, dsl -> {
            apoyo.anotar(dsl, v.id(), "ACTUALIZACION", operador, null, "CU-145: invitacion reenviada", ctx);
            return null;
        });
        return apoyo.conPersona(v, Optional.of(true), ctx);
    }

    public List<MiSocio> misSocios(ContextoSesion ctx) {
        return tx.comoSistema(ctx, dsl -> usuarios.misSocios(dsl, ctx.usuarioId()));
    }

    /** {@code consultarRepresentacion}: el vinculo ACTIVO con rol y el estado del socio; si no, 404. */
    public record Representacion(
            UUID socioId,
            UUID usuarioId,
            String rol,
            Set<PermisoDelSocio> permisosDeDinero,
            boolean todasLasSucursales,
            List<UUID> sucursalesPermitidas,
            String estadoSocio,
            boolean frenado) {}

    public Representacion representacion(UUID socioId, UUID usuarioId, ContextoSesion ctx) {
        return tx.comoSistema(ctx, dsl -> {
            VinculoDelSocio v = usuarios.deUsuario(dsl, socioId, usuarioId)
                    .filter(x -> x.activo() && x.acceso() != null)
                    .orElseThrow(ErrorDeSocio::noEncontrado);
            return new Representacion(
                    socioId,
                    usuarioId,
                    rolParaLaBilletera(v.acceso()),
                    PermisoDelSocio.DE_DINERO.stream().filter(v.acceso()::puede).collect(Collectors.toSet()),
                    v.acceso().todasLasSucursales(),
                    usuarios.sucursalesActivas(dsl, socioId).stream()
                            .filter(v.acceso()::alcanza)
                            .toList(),
                    usuarios.estadoDelSocio(dsl, socioId).orElseThrow(),
                    usuarios.frenado(dsl, socioId));
        });
    }

    /**
     * El rol para un nucleo-financiero que todavia no lee {@code permisosDeDinero}: su ADMIN retira Y cambia la cuenta
     * bancaria, asi que solo lo recibe quien tiene los dos permisos. Con uno solo puede mirar (VENTAS) hasta que nucleo
     * los distinga: nunca un rol que habilite mas. ATENCION no ve dinero.
     */
    static String rolParaLaBilletera(AccesoDelSocio a) {
        if (a.puede(PermisoDelSocio.BILLETERA_RETIRAR) && a.puede(PermisoDelSocio.CUENTA_BANCARIA_GESTIONAR)) {
            return RolDelSocio.ADMIN.name();
        }
        return (a.puede(PermisoDelSocio.BILLETERA_VER) ? RolDelSocio.VENTAS : RolDelSocio.ATENCION).name();
    }
}
