package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.RolDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio.MiSocio;
import bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio;
import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * CU-145 · Invitar y administrar a los usuarios del socio (lado publicidad). Organismo: invita llamando a identidad
 * {@code invitarUsuarioDeSocio} con la MISMA clave FUERA de toda transaccion y recien con su respuesta crea el vinculo
 * (identidad caida → 503 AP-CU145-05, sin vinculo a medias); lista, cambia el rol y revoca con «queda un ADMIN» como
 * precondicion en la escritura (409 AP-CU145-04); al revocar el ULTIMO vinculo del usuario pide a identidad
 * {@code revocarAccesoDeSocio} despues del commit (si identidad no responde, el portal ya no lo deja entrar: sin vinculo
 * es 404; repetir la revocacion reintenta). R-PUB-08 (la clave identifica la operacion), R-SEG-01 y R-SEG-08 (solo un
 * ADMIN administra; nadie se da permisos que no tiene) se cumplen aca y en {@link RolesDelSocio}.
 */
@Service
public class CU145UsuariosDelSocio {

    private final TransaccionDeSocios tx;
    private final RolesDelSocio roles;
    private final UsuariosDelSocioRepositorio usuarios;
    private final AccesosDeIdentidad identidad;
    private final Reloj reloj;

    public CU145UsuariosDelSocio(
            TransaccionDeSocios tx,
            RolesDelSocio roles,
            UsuariosDelSocioRepositorio usuarios,
            AccesosDeIdentidad identidad,
            Reloj reloj) {
        this.tx = tx;
        this.roles = roles;
        this.usuarios = usuarios;
        this.identidad = identidad;
        this.reloj = reloj;
    }

    /** El vinculo y, si se acaba de invitar, el nombre de pila e inicial que dio quien invito (no se guarda). */
    public record Usuario(VinculoDelSocio vinculo, Optional<String> nombre) {}

    public Usuario invitar(
            UUID socioId,
            String correo,
            String nombre,
            String rol,
            String clave,
            ContextoSesion ctx,
            boolean operador) {
        UUID id = UUID.nameUUIDFromBytes(("representante-socio:" + clave).getBytes(StandardCharsets.UTF_8));
        var previo = tx.comoSistema(ctx, dsl -> {
            RolDelSocio quien = administra(roles.resolver(dsl, socioId, ctx, operador));
            if (quien == RolDelSocio.OPERADOR && !usuarios.versionInicialLista(dsl, socioId)) {
                throw versionNoLista();
            }
            return usuarios.porId(dsl, id);
        });
        if (previo.isPresent()) {
            if (!previo.get().socioId().equals(socioId)
                    || !rol.equals(previo.get().rol())) {
                throw new ErrorDeNegocio(CodigoError.de(145, 8), "Esa clave ya identifica otra operacion.");
            }
            return new Usuario(previo.get(), Optional.of(pilaEInicial(nombre)));
        }
        var invitacion = identidad.invitar(correo, nombre, socioId, clave);
        switch (invitacion.desenlace()) {
            case NO_DISPONIBLE ->
                throw ErrorDeSocio.noDisponible(
                        "AP-CU145-05", "No pudimos enviar la invitacion ahora. Proba de nuevo en unos minutos.");
            case RECHAZADO ->
                throw new ErrorDeNegocio(
                        CodigoError.de(
                                145,
                                Integer.parseInt(invitacion
                                        .codigo()
                                        .substring(invitacion.codigo().length() - 2))),
                        "Ese correo no se puede invitar al portal.");
            default -> {}
        }
        UUID usuarioId = invitacion.usuarioId();
        VinculoDelSocio v = tx.comoSistema(ctx, dsl -> {
            RolDelSocio quien = administra(roles.resolver(dsl, socioId, ctx, operador));
            if (quien == RolDelSocio.OPERADOR && !usuarios.versionInicialLista(dsl, socioId)) {
                throw versionNoLista();
            }
            var existente = usuarios.deUsuario(dsl, socioId, usuarioId);
            if (existente.isPresent()) {
                if (existente.get().id().equals(id)) {
                    return existente.get(); // la misma operacion
                }
                if ("ACTIVO".equals(existente.get().estado()) && existente.get().rol() != null) {
                    throw ErrorDeSocio.conflicto("AP-CU145-01", "Esa persona ya es usuaria de este socio.");
                }
                usuarios.reactivar(dsl, socioId, usuarioId, rol);
                return usuarios.deUsuario(dsl, socioId, usuarioId).orElseThrow();
            }
            usuarios.vincular(
                    dsl,
                    id,
                    socioId,
                    usuarioId,
                    rol,
                    ctx.usuarioId(),
                    reloj.ahora().atOffset(ZoneOffset.UTC));
            return usuarios.porId(dsl, id).orElseThrow();
        });
        return new Usuario(v, Optional.of(pilaEInicial(nombre)));
    }

    /**
     * D9 (H7.S5.M2 fila 25): cuando el que lista es un OPERADOR del backoffice deja una fila de rastro por persona
     * vinculada (misma transaccion, sin origen no se lee). Si lista el propio administrador del socio no hay lectura de
     * datos de un tercero ajeno al negocio: no se escribe (y la RLS del rastro lo reserva a operadores).
     */
    public List<VinculoDelSocio> listar(UUID socioId, ContextoSesion ctx, boolean operador, String ipOrigen) {
        return tx.comoSistema(ctx, dsl -> {
            administra(roles.resolver(dsl, socioId, ctx, operador));
            List<VinculoDelSocio> vinculos = usuarios.delSocio(dsl, socioId);
            if (operador) {
                vinculos.stream()
                        .map(VinculoDelSocio::usuarioId)
                        .distinct()
                        .forEach(persona -> bo.aportaya.plataforma.datos.RastroDeLectura.registrar(
                                dsl,
                                ctx.usuarioId(),
                                persona,
                                "FICHA_PARTICIPANTE",
                                "CU-145: usuarios del socio (PUBLICIDAD_ANUNCIANTES)",
                                ipOrigen,
                                reloj.ahora().atOffset(ZoneOffset.UTC)));
            }
            return vinculos;
        });
    }

    public VinculoDelSocio cambiarRol(
            UUID socioId, UUID representanteId, String rol, ContextoSesion ctx, boolean operador) {
        return tx.comoSistema(ctx, dsl -> {
            administra(roles.resolver(dsl, socioId, ctx, operador));
            VinculoDelSocio v = usuarios.deSocio(dsl, socioId, representanteId).orElseThrow(ErrorDeSocio::noEncontrado);
            if (!"ACTIVO".equals(v.estado())) {
                throw ErrorDeSocio.noEncontrado();
            }
            if (rol.equals(v.rol())) {
                return v; // repetido: nada cambia
            }
            usuarios.bloquearAdmins(dsl, socioId);
            if (usuarios.cambiar(dsl, socioId, representanteId, rol, "ACTIVO") != 1) {
                throw ultimoAdmin();
            }
            return usuarios.deSocio(dsl, socioId, representanteId).orElseThrow();
        });
    }

    public VinculoDelSocio revocar(
            UUID socioId, UUID representanteId, String clave, ContextoSesion ctx, boolean operador) {
        VinculoDelSocio v = tx.comoSistema(ctx, dsl -> {
            administra(roles.resolver(dsl, socioId, ctx, operador));
            VinculoDelSocio actual =
                    usuarios.deSocio(dsl, socioId, representanteId).orElseThrow(ErrorDeSocio::noEncontrado);
            if ("REVOCADO".equals(actual.estado())) {
                return actual; // repetido
            }
            usuarios.bloquearAdmins(dsl, socioId);
            if (usuarios.cambiar(dsl, socioId, representanteId, actual.rol(), "REVOCADO") != 1) {
                throw ultimoAdmin();
            }
            return usuarios.deSocio(dsl, socioId, representanteId).orElseThrow();
        });
        boolean leQuedan = tx.comoSistema(ctx, dsl -> usuarios.otrosVinculosActivos(dsl, v.usuarioId()));
        if (!leQuedan && !identidad.revocar(v.usuarioId(), clave)) {
            // Despues del commit: el vinculo YA quedo REVOCADO (el portal le da 404), pero identidad no confirmo que le
            // quito el acceso. No se responde 200 (R0-641 #6): 503, y repetir con la misma clave vuelve a llamar.
            throw ErrorDeSocio.noDisponible(
                    "AP-CU145-05",
                    "Quitamos el acceso al socio, pero falta confirmarlo. Proba de nuevo en unos minutos.");
        }
        return v;
    }

    public List<MiSocio> misSocios(ContextoSesion ctx) {
        return tx.comoSistema(ctx, dsl -> usuarios.misSocios(dsl, ctx.usuarioId()));
    }

    /** {@code consultarRepresentacion}: el vinculo ACTIVO con rol y el estado del socio; si no, 404. */
    public record Representacion(UUID socioId, UUID usuarioId, String rol, String estadoSocio) {}

    public Representacion representacion(UUID socioId, UUID usuarioId, ContextoSesion ctx) {
        return tx.comoSistema(ctx, dsl -> {
            VinculoDelSocio v = usuarios.deUsuario(dsl, socioId, usuarioId)
                    .filter(x -> "ACTIVO".equals(x.estado()) && x.rol() != null)
                    .orElseThrow(ErrorDeSocio::noEncontrado);
            return new Representacion(
                    socioId,
                    usuarioId,
                    v.rol(),
                    usuarios.estadoDelSocio(dsl, socioId).orElseThrow());
        });
    }

    private static RolDelSocio administra(RolDelSocio rol) {
        if (!rol.administra()) {
            throw ErrorDeSocio.rolInsuficiente("AP-CU145-03");
        }
        return rol;
    }

    private static ErrorDeSocio versionNoLista() {
        return ErrorDeSocio.conflicto(
                "AP-CU145-02",
                "El socio tiene que estar ACTIVO y con al menos un producto cargado antes del primer ADMIN.");
    }

    private static ErrorDeSocio ultimoAdmin() {
        return ErrorDeSocio.conflicto("AP-CU145-04", "El socio tiene que quedar con al menos un ADMIN.");
    }

    /** «Maria Fernanda Quispe» → «Maria Q.»: lo minimo para reconocer a alguien (respuesta minima, regla 90.1.8). */
    static String pilaEInicial(String nombre) {
        String[] partes = nombre.trim().split("\\s+");
        if (partes.length == 1) {
            return partes[0];
        }
        return partes[0] + " " + partes[partes.length - 1].charAt(0) + ".";
    }
}
