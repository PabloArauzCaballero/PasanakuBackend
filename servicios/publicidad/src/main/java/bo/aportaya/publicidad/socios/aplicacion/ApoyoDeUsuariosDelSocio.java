package bo.aportaya.publicidad.socios.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.socios.dominio.AccesoDelSocio;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad;
import bo.aportaya.publicidad.socios.dominio.AccesosDeIdentidad.Persona;
import bo.aportaya.publicidad.socios.dominio.ErrorDeSocio;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio.Tope;
import bo.aportaya.publicidad.socios.dominio.PermisoDelSocio;
import bo.aportaya.publicidad.socios.dominio.VinculoDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.BitacoraDelSocio;
import bo.aportaya.publicidad.socios.infraestructura.PartesDelNegocioRepositorio;
import bo.aportaya.publicidad.socios.infraestructura.UsuariosDelSocioRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Lo que comparten las operaciones de CU-145 (E7): quien administra, a quien puede tocar, el cupo y la bitacora. */
@Component
public class ApoyoDeUsuariosDelSocio {

    private final RolesDelSocio roles;
    private final UsuariosDelSocioRepositorio usuarios;
    private final PartesDelNegocioRepositorio partes;
    private final AccesosDeIdentidad identidad;
    private final LimitesDelPaquete limites;
    private final BitacoraDelSocio bitacora;
    private final Reloj reloj;

    public ApoyoDeUsuariosDelSocio(
            RolesDelSocio roles,
            UsuariosDelSocioRepositorio usuarios,
            PartesDelNegocioRepositorio partes,
            AccesosDeIdentidad identidad,
            LimitesDelPaquete limites,
            BitacoraDelSocio bitacora,
            Reloj reloj) {
        this.roles = roles;
        this.usuarios = usuarios;
        this.partes = partes;
        this.identidad = identidad;
        this.limites = limites;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    /** {@code persona} vacia: identidad no respondio; {@code enviada} solo al invitar o reenviar. */
    public record Usuario(
            VinculoDelSocio vinculo, Optional<Persona> persona, Optional<Boolean> enviada, boolean esMio) {}

    AccesoDelSocio administrador(DSLContext dsl, UUID socioId, ContextoSesion ctx, boolean operador) {
        AccesoDelSocio quien =
                roles.exigir(dsl, socioId, ctx, operador, PermisoDelSocio.USUARIOS_ADMINISTRAR, "AP-CU145-03");
        if (quien.esOperador() && partes.esParte(dsl, socioId, ctx.usuarioId())) {
            throw ErrorDeSocio.rolInsuficiente(
                    "AP-CU145-03"); // R-PUB-35: desde AportaYa no se administra el negocio propio
        }
        return quien;
    }

    /** Igual, para sumar a alguien: el operador da accesos recien con el negocio aprobado y su paquete habilitado. */
    AccesoDelSocio quienInvita(DSLContext dsl, UUID socioId, ContextoSesion ctx, boolean operador) {
        AccesoDelSocio quien = administrador(dsl, socioId, ctx, operador);
        if (quien.esOperador() && !usuarios.listoParaAccesos(dsl, socioId)) {
            throw ErrorDeSocio.conflicto(
                    "AP-CU145-02", "Antes de dar accesos hay que aprobar al negocio y habilitarle un paquete.");
        }
        return quien;
    }

    /** El vinculo de ESTE negocio (si no, 404) y solo si quien pide puede al menos lo mismo (si no, 403). */
    VinculoDelSocio tocable(DSLContext dsl, UUID socioId, UUID representanteId, AccesoDelSocio quien) {
        VinculoDelSocio v = usuarios.deSocio(dsl, socioId, representanteId)
                .filter(x -> x.acceso() != null)
                .orElseThrow(ErrorDeSocio::noEncontrado);
        if (!quien.abarca(v.acceso())) {
            throw AsignacionDeAcceso.noOtorgable();
        }
        return v;
    }

    void exigirCupo(DSLContext dsl, UUID socioId) {
        limites.exigirCupo(dsl, socioId, Tope.USUARIOS, () -> usuarios.activos(dsl, socioId), "AP-CU145-13");
    }

    static void exigirHecha(AccesosDeIdentidad.Invitacion i) {
        switch (i.desenlace()) {
            case NO_DISPONIBLE -> throw identidadCaida();
            case RECHAZADO ->
                throw new ErrorDeNegocio(
                        CodigoError.de(
                                145,
                                Integer.parseInt(i.codigo().substring(i.codigo().length() - 2))),
                        switch (i.codigo()) {
                            case "AP-CU145-09" ->
                                "Ese correo todavia no tiene cuenta: completa el telefono y la fecha de nacimiento.";
                            case "AP-CU145-10" ->
                                "No pudimos abrir la cuenta con esos datos. Revisalos con la persona.";
                            case "AP-CU145-15" ->
                                "Ya le mandamos varias invitaciones a esa persona hoy. Proba de nuevo mañana.";
                            default -> "Ese correo no se puede invitar al portal.";
                        });
            default -> {}
        }
    }

    Usuario conPersona(VinculoDelSocio v, Optional<Boolean> enviada, ContextoSesion ctx) {
        var persona = identidad.consultar(List.of(v.usuarioId())).flatMap(ps -> ps.stream()
                .filter(p -> p.usuarioId().equals(v.usuarioId()))
                .findFirst());
        return new Usuario(v, persona, enviada, v.usuarioId().equals(ctx.usuarioId()));
    }

    void anotar(
            DSLContext dsl,
            UUID vinculo,
            String accion,
            boolean operador,
            AccesoDelSocio acceso,
            String motivo,
            ContextoSesion ctx) {
        Map<String, Object> valor = acceso == null
                ? Map.of()
                : Map.of(
                        "rol", acceso.rol().name(),
                        "permisos",
                                acceso.permisos().stream()
                                        .map(Enum::name)
                                        .sorted()
                                        .toList(),
                        "todasLasSucursales", acceso.todasLasSucursales(),
                        "sucursales",
                                acceso.sucursales().stream()
                                        .map(UUID::toString)
                                        .sorted()
                                        .toList());
        bitacora.anotar(dsl, "representante_socio_comercial", vinculo, accion, operador, valor, motivo, ctx, ahora());
    }

    static ErrorDeSocio identidadCaida() {
        return ErrorDeSocio.noDisponible(
                "AP-CU145-05", "No pudimos completar esto ahora. No cambio nada: proba de nuevo en unos minutos.");
    }

    OffsetDateTime ahora() {
        return reloj.ahora().atOffset(ZoneOffset.UTC);
    }
}
