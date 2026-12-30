package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.aplicacion.CU08AsignarRol.EntradaAsignacion;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Resultado;
import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Solicitud;
import bo.aportaya.identidad.dominio.ReglasDeRolPersonalizado;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Dar un rol con algun permiso {@code ALTO} o {@code CRITICO} pide dos personas (ADR-095): una lo pide y otra, que no es
 * ella ni quien lo recibe, lo aprueba. El mismo umbral y la misma bandeja que los cambios de un rol (CU-135).
 */
final class AsignacionesPedidas {

    static final String TIPO = "ASIGNAR";

    /** El largo de {@code solicitud_cambio_rol.motivo}; la justificacion entera queda en la propuesta. */
    private static final int LARGO_DEL_MOTIVO = 160;

    private final RolesPersonalizadosRepositorio roles = new RolesPersonalizadosRepositorio();
    private final GobiernoDeAccesosRepositorio gobierno = new GobiernoDeAccesosRepositorio();
    private final AccesosRepositorio accesos;
    private final CU08AsignarRol asignar;
    private final EventosDeRoles eventos;

    AsignacionesPedidas(Datos datos, AccesosRepositorio accesos, AvisoDeAcceso aviso, Reloj reloj) {
        this.accesos = accesos;
        this.asignar = new CU08AsignarRol(datos, accesos, new AccesoRepositorio(), aviso, reloj);
        this.eventos = new EventosDeRoles(aviso, reloj);
    }

    /** Si ese rol tiene algun permiso ALTO o CRITICO y por eso lo tiene que aprobar otra persona. */
    boolean haceFalta(DSLContext dsl, UUID rolId) {
        Set<String> permisos = accesos.permisosDelRol(dsl, rolId);
        return ReglasDeRolPersonalizado.exigeCuatroOjos(permisos, roles.riesgoDe(dsl, permisos));
    }

    /** La solicitud que queda esperando, o vacio si el rol se puede dar en el acto. Pedir lo mismo no la duplica. */
    Optional<UUID> pedirSiHaceFalta(
            DSLContext dsl, UUID rolId, AsignacionPedida pedida, ContextoSesion ctx, OffsetDateTime ahora) {
        if (!haceFalta(dsl, rolId)) {
            return Optional.empty();
        }
        // Un duplicado tampoco queda esperando aprobacion.
        asignar.exigirRolQueSeSigueDando(
                dsl, rolId, accesos.ambitoDelRol(dsl, rolId).orElse(""));
        Set<String> permisos = accesos.permisosDelRol(dsl, rolId);
        // El conflicto se dice ya: nadie tiene que aprobar algo que la regla va a rechazar igual.
        asignar.exigirSinConflicto(dsl, pedida.usuarioId(), rolId, ahora);
        accesos.exigirUnSoloCargo(dsl, pedida.usuarioId(), rolId, ahora);
        Optional<UUID> yaPedida = roles.asignacionPendiente(dsl, rolId, pedida.usuarioId());
        if (yaPedida.isPresent()) {
            Solicitud vieja =
                    PropuestaDeRol.leer(roles.solicitud(dsl, yaPedida.get()).orElseThrow());
            if (!ReglasDeRolPersonalizado.solicitudVencida(vieja.propuestaEn(), ahora)) {
                exigirQueSeaElMismo(vieja, pedida);
                return yaPedida;
            }
            // Un pedido vencido ya no se puede aprobar: el nuevo lo reemplaza sin esperar a que otra persona lo
            // rechace.
            roles.vencer(dsl, vieja.id(), ahora);
        }
        var rol = roles.rol(dsl, rolId).orElseThrow();
        String justificacion = pedida.justificacion();
        UUID solicitud = roles.insertarSolicitud(
                dsl,
                TIPO,
                rolId,
                PropuestaDeRol.serializar(rol.codigo(), rol.nombre(), rol.descripcion(), permisos, pedida),
                justificacion.substring(0, Math.min(LARGO_DEL_MOTIVO, justificacion.length())),
                ctx.usuarioId(),
                ahora);
        eventos.emitir(
                dsl,
                "identidad.rol_solicitado",
                rolId,
                ctx,
                justificacion,
                Map.of(
                        "tipo", TIPO,
                        "rolCodigo", rol.codigo(),
                        "solicitudId", solicitud.toString(),
                        "afectadoId", pedida.usuarioId().toString()));
        return Optional.of(solicitud);
    }

    /**
     * Despues de dar un rol en el acto: si mientras tanto le sumaron un permiso alto, ya no alcanza con una persona. La
     * escritura espero el candado del catalogo, asi que aca se ve el rol como queda. El rechazo deshace la asignacion.
     */
    void exigirQueSigaSinHacerFalta(DSLContext dsl, UUID rolId) {
        if (haceFalta(dsl, rolId)) {
            throw rolCambiado();
        }
    }

    private static ErrorDeNegocio rolCambiado() {
        return new ErrorDeNegocio(
                ReglasDeRolPersonalizado.SOLICITUD_DESACTUALIZADA,
                "Le cambiaron los permisos a ese rol mientras lo dabas. Volve a intentarlo.");
    }

    /** Con otro plazo u otra razon no es el mismo pedido: decir que si dejaria aprobado algo distinto. */
    private static void exigirQueSeaElMismo(Solicitud vieja, AsignacionPedida nueva) {
        AsignacionPedida anterior = vieja.asignacion().orElseThrow();
        boolean mismoPlazo = anterior.vigenteHasta()
                .map(OffsetDateTime::toInstant)
                .equals(nueva.vigenteHasta().map(OffsetDateTime::toInstant));
        if (!mismoPlazo || !anterior.justificacion().equals(nueva.justificacion())) {
            throw new ErrorDeNegocio(
                    ReglasDeRolPersonalizado.YA_HAY_OTRA_SOLICITUD,
                    "Ya hay un pedido de este rol para esa persona, con otro plazo u otra justificacion. Otra"
                            + " persona tiene que resolverlo antes de pedirlo de nuevo.");
        }
    }

    /** La segunda persona aprobo: recien ahora se escribe la asignacion, a su nombre y con todas las reglas de nuevo. */
    Resultado aplicar(DSLContext dsl, Solicitud s, String motivo, ContextoSesion ctx, OffsetDateTime ahora) {
        AsignacionPedida pedida = s.asignacion().orElseThrow();
        boolean vencida = pedida.vigenteHasta().filter(h -> !h.isAfter(ahora)).isPresent();
        boolean cambioElRol = !accesos.permisosDelRol(dsl, s.rolId()).equals(s.permisos());
        boolean noEsOperador = !"ACTIVO"
                .equals(gobierno.estadoDelOperador(dsl, pedida.usuarioId()).orElse(""));
        if (vencida || cambioElRol || noEsOperador) {
            throw new ErrorDeNegocio(
                    ReglasDeRolPersonalizado.SOLICITUD_DESACTUALIZADA,
                    "Desde que se pidio cambio el rol, vencio el plazo o la persona ya no esta activa. Rechazala y"
                            + " pedila de nuevo.");
        }
        asignar.ejecutar(
                new EntradaAsignacion(
                        pedida.usuarioId(),
                        s.rolId(),
                        pedida.ambito(),
                        Optional.empty(),
                        pedida.vigenteHasta(),
                        pedida.justificacion() + " · Aprobada: " + motivo),
                ctx);
        if (!accesos.permisosDelRol(dsl, s.rolId()).equals(s.permisos())) {
            throw rolCambiado();
        }
        return new Resultado("APLICADO", s.rolId(), s.id());
    }
}
