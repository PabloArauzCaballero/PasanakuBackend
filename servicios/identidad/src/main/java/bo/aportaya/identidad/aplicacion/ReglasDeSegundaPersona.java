package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Solicitud;
import bo.aportaya.identidad.dominio.ReglasDeRolPersonalizado;
import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio.FilaDeSolicitud;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/** Que la segunda persona sea de verdad otra, y que lo que aprueba siga siendo lo que se pidio (ADR-095). */
final class ReglasDeSegundaPersona {

    private final RolesPersonalizadosRepositorio roles;
    private final GobiernoDeAccesosRepositorio gobierno = new GobiernoDeAccesosRepositorio();

    ReglasDeSegundaPersona(RolesPersonalizadosRepositorio roles) {
        this.roles = roles;
    }

    /** Antes de aprobar: el pedido no vencio, quien lo hizo sigue activo y quien aprueba no le debe el acceso solo a el. */
    void exigirQuePuedaAprobar(DSLContext dsl, FilaDeSolicitud pedido, ContextoSesion ctx, OffsetDateTime ahora) {
        boolean vencido = ReglasDeRolPersonalizado.solicitudVencida(pedido.propuestaEn(), ahora);
        boolean sinQuienLoSostenga = !"ACTIVO"
                .equals(gobierno.estadoDelOperador(dsl, pedido.propuestaPor()).orElse(""));
        if (vencido || sinQuienLoSostenga) {
            throw new ErrorDeNegocio(
                    ReglasDeRolPersonalizado.SOLICITUD_DESACTUALIZADA,
                    "El pedido vencio o quien lo hizo ya no esta activo. Rechazalo y que se pida de nuevo.");
        }
        exigirAprobadorConfirmado(dsl, pedido, ctx, ahora);
    }

    /** Quien resuelve no le debe el acceso solo a quien pidio. */
    void exigirAprobadorConfirmado(DSLContext dsl, FilaDeSolicitud pedido, ContextoSesion ctx, OffsetDateTime ahora) {
        if (gobierno.debeSuAccesoSoloA(dsl, ctx.usuarioId(), pedido.propuestaPor(), ahora)) {
            throw new ErrorDeNegocio(
                    ReglasDeRolPersonalizado.APROBADOR_SIN_CONFIRMAR,
                    "Tu acceso te lo dio quien hace este pedido y nadie mas lo confirmo. Lo tiene que aprobar otra persona.");
        }
    }

    /**
     * Quien aprueba vio quienes recibirian los permisos: si esa lista cambio desde el pedido, no es lo que aprobo.
     *
     * <p>Va DESPUES de escribir los permisos y no antes: esa escritura toma el candado del catalogo (R-SEG-21), asi que nadie
     * puede recibir el rol entre esta comprobacion y el commit. El rechazo deshace todo.
     */
    void exigirLosMismosTitulares(DSLContext dsl, Solicitud s, Set<String> agregados, OffsetDateTime ahora) {
        if (!agregados.isEmpty()
                && !Set.copyOf(roles.titularesVigentes(dsl, s.rolId(), ahora)).equals(Set.copyOf(s.titulares()))) {
            throw new ErrorDeNegocio(
                    ReglasDeRolPersonalizado.SOLICITUD_DESACTUALIZADA,
                    "Cambio quienes tienen este rol desde que se pidio. Rechaza el pedido y que se pida de nuevo.");
        }
    }

    /** Sumarle permisos a un rol es sumarselos a quien lo tiene: esa persona no lo propone ni lo aprueba (R-SEG-07). */
    void exigirQueNoSeaTitular(
            DSLContext dsl, UUID rolId, Set<String> agregados, ContextoSesion ctx, OffsetDateTime ahora) {
        if (!agregados.isEmpty() && roles.titularesVigentes(dsl, rolId, ahora).contains(ctx.usuarioId())) {
            throw new ErrorDeNegocio(
                    ReglasDeRolPersonalizado.TITULAR_DEL_ROL,
                    "Tenes este rol: no podes sumarle permisos ni aprobar que se los sumen.");
        }
    }
}
