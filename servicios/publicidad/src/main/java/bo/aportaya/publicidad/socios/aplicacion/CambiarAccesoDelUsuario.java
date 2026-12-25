package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.aplicacion.ApoyoDeUsuariosDelSocio.Usuario;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.EstadoDeAcceso;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Persona;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.SucursalesDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-145 · cambiar o quitar el acceso de un usuario del negocio (E7). El negocio no se queda sin un ADMIN que ya pueda
 * entrar: la precondicion va en la escritura, con los ADMIN bloqueados, asi que dos bajas simultaneas se ordenan.
 */
@Service
public class CambiarAccesoDelUsuario {

    private final TransaccionDeSocios tx;
    private final UsuariosDelSocioRepositorio usuarios;
    private final AccesosDeIdentidad identidad;
    private final SucursalesDelSocio sucursales;
    private final ApoyoDeUsuariosDelSocio apoyo;

    public CambiarAccesoDelUsuario(
            TransaccionDeSocios tx,
            UsuariosDelSocioRepositorio usuarios,
            AccesosDeIdentidad identidad,
            SucursalesDelSocio sucursales,
            ApoyoDeUsuariosDelSocio apoyo) {
        this.tx = tx;
        this.usuarios = usuarios;
        this.identidad = identidad;
        this.sucursales = sucursales;
        this.apoyo = apoyo;
    }

    public Usuario editar(
            UUID socioId,
            UUID representanteId,
            AsignacionDeAcceso pedido,
            int version,
            ContextoSesion ctx,
            boolean operador) {
        VinculoDelSocio objetivo = tx.comoSistema(
                ctx,
                dsl -> apoyo.tocable(dsl, socioId, representanteId, apoyo.administrador(dsl, socioId, ctx, operador)));
        if (!objetivo.activo()) {
            throw ErrorDeSocio.noEncontrado();
        }
        boolean dejaDeAdministrar = "ADMIN".equals(objetivo.rol()) && !"ADMIN".equals(pedido.rol());
        Otros otros = dejaDeAdministrar ? otrosAdministradores(socioId, objetivo, ctx, operador) : Otros.NO_HACEN_FALTA;
        VinculoDelSocio v = tx.comoSistema(ctx, dsl -> {
            AccesoDelSocio quien = apoyo.administrador(dsl, socioId, ctx, operador);
            VinculoDelSocio actual = apoyo.tocable(dsl, socioId, representanteId, quien);
            AccesoDelSocio acceso = pedido.validar(dsl, socioId, quien, sucursales);
            if (actual.version() != version) {
                throw ErrorDeSocio.versionVieja("AP-CU145-12");
            }
            if (acceso.equals(actual.acceso())) {
                return actual; // repetido: nada cambia
            }
            usuarios.bloquearAdmins(dsl, socioId);
            if (usuarios.cambiar(
                            dsl,
                            socioId,
                            actual,
                            acceso.rol().name(),
                            acceso.todasLasSucursales(),
                            "ACTIVO",
                            otros.conAcceso(),
                            otros.exigir(),
                            apoyo.ahora())
                    != 1) {
                throw rechazoDelCambio(dsl, socioId, actual);
            }
            usuarios.fijarAcceso(dsl, actual.id(), acceso, ctx.usuarioId(), apoyo.ahora());
            apoyo.anotar(dsl, actual.id(), "CAMBIO_PERMISOS", operador, acceso, "CU-145: acceso cambiado", ctx);
            return usuarios.porId(dsl, actual.id()).orElseThrow();
        });
        return apoyo.conPersona(v, Optional.empty(), ctx);
    }

    public Usuario revocar(UUID socioId, UUID representanteId, String clave, ContextoSesion ctx, boolean operador) {
        VinculoDelSocio objetivo = tx.comoSistema(
                ctx,
                dsl -> apoyo.tocable(dsl, socioId, representanteId, apoyo.administrador(dsl, socioId, ctx, operador)));
        Otros otros = objetivo.activo() && "ADMIN".equals(objetivo.rol())
                ? otrosAdministradores(socioId, objetivo, ctx, operador)
                : Otros.NO_HACEN_FALTA;
        VinculoDelSocio v = tx.comoSistema(ctx, dsl -> {
            VinculoDelSocio actual =
                    apoyo.tocable(dsl, socioId, representanteId, apoyo.administrador(dsl, socioId, ctx, operador));
            if (!actual.activo()) {
                return actual; // repetido
            }
            usuarios.bloquearAdmins(dsl, socioId);
            if (usuarios.cambiar(
                            dsl,
                            socioId,
                            actual,
                            actual.rol(),
                            actual.acceso().todasLasSucursales(),
                            "REVOCADO",
                            otros.conAcceso(),
                            otros.exigir(),
                            apoyo.ahora())
                    != 1) {
                throw rechazoDelCambio(dsl, socioId, actual);
            }
            apoyo.anotar(dsl, actual.id(), "CAMBIO_ESTADO", operador, null, "CU-145: acceso revocado", ctx);
            return usuarios.porId(dsl, actual.id()).orElseThrow();
        });
        boolean leQuedan = tx.comoSistema(ctx, dsl -> usuarios.otrosVinculosActivos(dsl, v.usuarioId()));
        if (!leQuedan && !identidad.revocar(v.usuarioId(), clave)) {
            // Despues del commit: el vinculo YA quedo REVOCADO (el portal le da 404), pero identidad no confirmo que le
            // quito el acceso. No se responde 200 (R0-641 #6): 503, y repetir con la misma clave vuelve a llamar.
            throw ErrorDeSocio.noDisponible(
                    "AP-CU145-05",
                    "Quitamos el acceso al socio, pero falta confirmarlo. Proba de nuevo en unos minutos.");
        }
        return apoyo.conPersona(v, Optional.empty(), ctx);
    }

    // ------------------------------------------------------------------ apoyo

    /** Los demas ADMIN que ya pueden entrar, y si el cambio exige que haya uno. */
    private record Otros(Set<UUID> conAcceso, boolean exigir) {
        static final Otros NO_HACEN_FALTA = new Otros(Set.of(), false);
    }

    /**
     * Se pregunta a identidad fuera de la transaccion (regla 98.3). El operador si puede sacar al unico ADMIN cuando esa
     * persona nunca activo su acceso: es como se corrige un correo mal escrito, y el negocio no pierde a nadie.
     */
    private Otros otrosAdministradores(UUID socioId, VinculoDelSocio objetivo, ContextoSesion ctx, boolean operador) {
        List<UUID> admins = tx.comoSistema(ctx, dsl -> usuarios.bloquearAdmins(dsl, socioId));
        Set<UUID> conAcceso = identidad.consultar(admins).orElseThrow(ApoyoDeUsuariosDelSocio::identidadCaida).stream()
                .filter(p -> p.acceso() == EstadoDeAcceso.ACTIVO)
                .map(Persona::usuarioId)
                .collect(Collectors.toSet());
        boolean nuncaEntro = !conAcceso.contains(objetivo.usuarioId());
        return new Otros(conAcceso, !(operador && nuncaEntro));
    }

    private ErrorDeSocio rechazoDelCambio(DSLContext dsl, UUID socioId, VinculoDelSocio leido) {
        VinculoDelSocio ahora = usuarios.deSocio(dsl, socioId, leido.id()).orElseThrow(ErrorDeSocio::noEncontrado);
        return ahora.version() != leido.version()
                ? ErrorDeSocio.versionVieja("AP-CU145-12")
                : ErrorDeSocio.conflicto(
                        "AP-CU145-04",
                        "El negocio tiene que quedar con al menos una persona administradora que ya pueda entrar.");
    }
}
