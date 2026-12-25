package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.publicidad.socios.aplicacion.ApoyoDeUsuariosDelSocio.Usuario;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.SucursalesDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;

/**
 * CU-145 (E7) · asigna rol a quien quedo vinculada sin ninguno, de antes de los roles del portal. Un vinculo sin rol no
 * deja entrar y nadie le adivina uno: lo elige una persona, con las mismas reglas que invitar (nadie da lo que no tiene,
 * dinero solo con todas las sucursales, cupo del paquete, negocio aprobado) y con version y bitacora.
 */
@Service
public class AsignarRolAVinculo {

    private final TransaccionDeSocios tx;
    private final UsuariosDelSocioRepositorio usuarios;
    private final AccesosDeIdentidad identidad;
    private final SucursalesDelSocio sucursales;
    private final ApoyoDeUsuariosDelSocio apoyo;

    public AsignarRolAVinculo(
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

    private record Paso(VinculoDelSocio vinculo, AccesoDelSocio acceso) {
        boolean yaEstaba() {
            return acceso.equals(vinculo.acceso());
        }
    }

    public Usuario asignar(
            UUID socioId,
            UUID representanteId,
            AsignacionDeAcceso pedido,
            int version,
            String clave,
            ContextoSesion ctx,
            boolean operador) {
        Paso previo =
                tx.comoSistema(ctx, dsl -> comprobar(dsl, socioId, representanteId, pedido, version, ctx, operador));
        if (previo.yaEstaba()) {
            return apoyo.conPersona(previo.vinculo(), Optional.empty(), ctx);
        }
        // Identidad primero y fuera de la transaccion: si no responde, el vinculo sigue como estaba (regla 98.3).
        var invitacion = identidad.habilitar(previo.vinculo().usuarioId(), clave);
        if (invitacion.desenlace() == AccesosDeIdentidad.Desenlace.RECHAZADO && invitacion.codigo() == null) {
            throw ErrorDeSocio.noEncontrado();
        }
        ApoyoDeUsuariosDelSocio.exigirHecha(invitacion);
        VinculoDelSocio v = tx.comoSistema(ctx, dsl -> {
            // De nuevo: mientras identidad respondia, algo pudo cambiar.
            Paso p = comprobar(dsl, socioId, representanteId, pedido, version, ctx, operador);
            if (p.yaEstaba()) {
                return p.vinculo();
            }
            AccesoDelSocio a = p.acceso();
            if (usuarios.cambiar(
                            dsl,
                            socioId,
                            p.vinculo(),
                            a.rol().name(),
                            a.todasLasSucursales(),
                            "ACTIVO",
                            Set.of(),
                            false)
                    != 1) {
                throw ErrorDeSocio.versionVieja("AP-CU145-12");
            }
            usuarios.fijarAcceso(dsl, representanteId, a, ctx.usuarioId(), apoyo.ahora());
            apoyo.anotar(
                    dsl,
                    representanteId,
                    "CAMBIO_PERMISOS",
                    operador,
                    a,
                    "CU-145: rol asignado a un vinculo sin rol",
                    ctx);
            return usuarios.porId(dsl, representanteId).orElseThrow();
        });
        return apoyo.conPersona(v, Optional.of(invitacion.enviada()), ctx);
    }

    private Paso comprobar(
            DSLContext dsl,
            UUID socioId,
            UUID representanteId,
            AsignacionDeAcceso pedido,
            int version,
            ContextoSesion ctx,
            boolean operador) {
        AccesoDelSocio quien = apoyo.quienInvita(dsl, socioId, ctx, operador);
        VinculoDelSocio v = usuarios.deSocio(dsl, socioId, representanteId)
                .filter(VinculoDelSocio::activo)
                .orElseThrow(ErrorDeSocio::noEncontrado);
        Paso paso = new Paso(v, pedido.validar(dsl, socioId, quien, sucursales));
        if (paso.yaEstaba()) {
            return paso; // repetido: nada cambia
        }
        if (v.rol() != null || v.version() != version) {
            throw ErrorDeSocio.versionVieja("AP-CU145-12"); // otra persona se lo dio antes: se vuelve a mirar
        }
        apoyo.exigirCupo(dsl, socioId);
        return paso;
    }
}
