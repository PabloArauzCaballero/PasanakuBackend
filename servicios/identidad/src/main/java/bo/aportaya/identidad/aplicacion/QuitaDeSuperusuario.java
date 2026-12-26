package bo.aportaya.identidad.aplicacion;

import static bo.aportaya.identidad.dominio.ReglasDeRolPersonalizado.SOLICITUD_DESACTUALIZADA;
import static bo.aportaya.identidad.dominio.ReglasDeRolPersonalizado.SOLICITUD_YA_RESUELTA;

import bo.aportaya.identidad.aplicacion.CU135GobernarRoles.Resultado;
import bo.aportaya.identidad.dominio.HechoDeAcceso;
import bo.aportaya.identidad.dominio.ReglasDeRolPersonalizado;
import bo.aportaya.identidad.infraestructura.AccesosRepositorio;
import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio;
import bo.aportaya.identidad.infraestructura.GobiernoDeAccesosRepositorio.Asignacion;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio;
import bo.aportaya.identidad.infraestructura.RolesPersonalizadosRepositorio.FilaDeSolicitud;
import bo.aportaya.identidad.infraestructura.SuperusuariosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Quitarle {@code SUPER_ADMIN} a alguien pide dos personas, y nunca puede faltar otra que pueda entrar con ese rol (CU-08,
 * condicion 268). La misma bandeja que los demas cambios a cuatro ojos (CU-135).
 *
 * <p>{@link #REVOCAR}: una lo pide y otra lo aprueba; hasta entonces no cambia nada. {@link #REVISAR}: la emergencia. Una
 * sola persona suspende la cuenta en el acto y otra revisa despues si estuvo bien.
 */
final class QuitaDeSuperusuario {

    static final String REVOCAR = "REVOCAR";
    static final String REVISAR = "REVISAR";

    /** El largo de {@code solicitud_cambio_rol.motivo}; el texto entero va en el evento. */
    private static final int LARGO_DEL_MOTIVO = 160;

    private final RolesPersonalizadosRepositorio roles = new RolesPersonalizadosRepositorio();
    private final GobiernoDeAccesosRepositorio gobierno = new GobiernoDeAccesosRepositorio();
    private final SuperusuariosRepositorio superusuarios = new SuperusuariosRepositorio();
    private final ReglasDeSegundaPersona segunda = new ReglasDeSegundaPersona(roles);
    private final AccesosRepositorio accesos;
    private final CU08RevocarRol revocar;
    private final EventosDeRoles eventos;
    private final BitacoraDeAccesos bitacora;

    QuitaDeSuperusuario(Datos datos, AccesosRepositorio accesos, AvisoDeAcceso aviso, Reloj reloj) {
        this.accesos = accesos;
        this.revocar = new CU08RevocarRol(datos, accesos, aviso, reloj);
        this.eventos = new EventosDeRoles(aviso, reloj);
        this.bitacora = new BitacoraDeAccesos(aviso);
    }

    static boolean esSuya(FilaDeSolicitud fila) {
        return REVOCAR.equals(fila.tipo()) || REVISAR.equals(fila.tipo());
    }

    boolean loTiene(DSLContext dsl, UUID usuario, OffsetDateTime ahora) {
        return superusuarios.asignacionVigente(dsl, usuario, ahora).isPresent();
    }

    /** Deja pedido que se le quite el rol. Vacio si esa asignacion no es de un superusuario vigente. */
    Optional<UUID> pedirSiHaceFalta(
            DSLContext dsl, Asignacion asignacion, String motivo, ContextoSesion ctx, OffsetDateTime ahora) {
        if (!SuperusuariosRepositorio.ROL_DE_SUPERUSUARIO.equals(asignacion.rolCodigo())
                || !asignacion.vigenteEn(ahora)) {
            return Optional.empty();
        }
        exigirOtroQuePuedaEntrar(dsl, asignacion.usuarioId(), ahora);
        Optional<UUID> yaPedida = roles.quitaPendiente(dsl, REVOCAR, asignacion.usuarioId());
        if (yaPedida.isPresent()) {
            var anterior = roles.solicitud(dsl, yaPedida.get()).orElseThrow();
            if (!ReglasDeRolPersonalizado.solicitudVencida(anterior.propuestaEn(), ahora)) {
                return yaPedida;
            }
            roles.vencer(dsl, anterior.id(), ahora);
        }
        return Optional.of(dejarPedido(dsl, REVOCAR, asignacion.rolId(), asignacion.usuarioId(), motivo, ctx, ahora));
    }

    /** Despues de suspender: deja la revision y dice si ya no queda ningun superusuario que pueda entrar. */
    RevisionDeSuspension dejarPorRevisar(
            DSLContext dsl, UUID usuario, String motivo, ContextoSesion ctx, OffsetDateTime ahora) {
        UUID rol = roles.idDelRol(dsl, SuperusuariosRepositorio.ROL_DE_SUPERUSUARIO)
                .orElseThrow();
        UUID solicitud = dejarPedido(dsl, REVISAR, rol, usuario, motivo, ctx, ahora);
        return new RevisionDeSuspension(solicitud, superusuarios.otrosQuePuedenEntrar(dsl, usuario, ahora) == 0);
    }

    /** La revision que espera por la suspension de esa persona. */
    Optional<RevisionDeSuspension> porRevisar(DSLContext dsl, UUID usuario, OffsetDateTime ahora) {
        return roles.quitaPendiente(dsl, REVISAR, usuario)
                .map(id -> new RevisionDeSuspension(id, superusuarios.otrosQuePuedenEntrar(dsl, usuario, ahora) == 0));
    }

    /** Mientras otra persona no revise la suspension, nadie la deshace ni la termina de una baja. */
    void exigirSuspensionRevisada(DSLContext dsl, UUID usuario) {
        if (roles.quitaPendiente(dsl, REVISAR, usuario).isPresent()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(8, 23),
                    "Esta suspension espera que otra persona la revise, en Roles, Pendientes de una segunda persona.");
        }
    }

    /** Dar de baja a un superusuario seria quitarle el rol con una sola persona. */
    void exigirQueYaNoLoSea(DSLContext dsl, UUID usuario, OffsetDateTime ahora) {
        if (loTiene(dsl, usuario, ahora)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(8, 22),
                    "Esta persona es superusuario. Pedi primero que se le quite ese rol: lo aprueba otra persona. Si es"
                            + " urgente, suspende la cuenta.");
        }
        exigirSuspensionRevisada(dsl, usuario);
    }

    Resultado aprobar(DSLContext dsl, FilaDeSolicitud fila, String motivo, ContextoSesion ctx, OffsetDateTime ahora) {
        UUID afectado = afectado(fila, ctx);
        if (REVISAR.equals(fila.tipo())) {
            // No vence ni depende de que siga activo quien suspendio: justamente eso es lo que hay que poder revisar.
            segunda.exigirAprobadorConfirmado(dsl, fila, ctx, ahora);
            resolver(dsl, fila, "APROBADA", motivo, ctx, ahora);
            revisada(dsl, fila, afectado, "CONFIRMADA", motivo, ctx, ahora);
            return new Resultado("APLICADO", fila.rolId().orElse(null), fila.id());
        }
        segunda.exigirQuePuedaAprobar(dsl, fila, ctx, ahora);
        // El candado va antes de contar: dos quitas a la vez a los dos ultimos no pasan las dos (IDCU-FRAGIL-101).
        accesos.serializarContinuidadDeAdministracion(dsl);
        UUID asignacion = superusuarios
                .asignacionVigente(dsl, afectado, ahora)
                .orElseThrow(() -> new ErrorDeNegocio(
                        SOLICITUD_DESACTUALIZADA, "Esa persona ya no tiene el rol. Rechaza el pedido."));
        exigirOtroQuePuedaEntrar(dsl, afectado, ahora);
        resolver(dsl, fila, "APROBADA", motivo, ctx, ahora);
        revocar.ejecutar(asignacion, recortar(fila.motivo() + " · Aprobada: " + motivo, 120), true, ctx);
        return new Resultado("APLICADO", fila.rolId().orElse(null), fila.id());
    }

    /** Rechazar una quita no cambia nada; rechazar una suspension devuelve la cuenta, sin roles (GU-14). */
    void rechazar(DSLContext dsl, FilaDeSolicitud fila, String motivo, ContextoSesion ctx, OffsetDateTime ahora) {
        UUID afectado = afectado(fila, ctx);
        resolver(dsl, fila, "RECHAZADA", motivo, ctx, ahora);
        if (REVISAR.equals(fila.tipo())) {
            gobierno.reactivarSuspendido(dsl, afectado);
            revisada(dsl, fila, afectado, "NO_CORRESPONDIA", motivo, ctx, ahora);
        }
    }

    private void exigirOtroQuePuedaEntrar(DSLContext dsl, UUID usuario, OffsetDateTime ahora) {
        if (superusuarios.otrosQuePuedenEntrar(dsl, usuario, ahora) == 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(8, 21),
                    "No queda otro superusuario que pueda entrar. Designa primero a otra persona, y que active su segundo"
                            + " factor.");
        }
    }

    private UUID dejarPedido(
            DSLContext dsl,
            String tipo,
            UUID rolId,
            UUID afectado,
            String motivo,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        var rol = roles.rol(dsl, rolId).orElseThrow();
        UUID solicitud = roles.insertarSolicitud(
                dsl,
                tipo,
                rolId,
                PropuestaDeRol.deQuita(rol, accesos.permisosDelRol(dsl, rolId), afectado),
                recortar(motivo, LARGO_DEL_MOTIVO),
                ctx.usuarioId(),
                ahora);
        eventos.emitir(
                dsl,
                "identidad.rol_solicitado",
                rolId,
                ctx,
                motivo,
                Map.of(
                        "tipo", tipo,
                        "rolCodigo", rol.codigo(),
                        "solicitudId", solicitud.toString(),
                        "afectadoId", afectado.toString()));
        return solicitud;
    }

    /** La persona afectada tampoco resuelve: podria ser la cuenta tomada. */
    private static UUID afectado(FilaDeSolicitud fila, ContextoSesion ctx) {
        UUID afectado = PropuestaDeRol.leer(fila).afectado().orElseThrow();
        ReglasDeGobierno.noSobreSiMismo(ctx, afectado);
        return afectado;
    }

    private void resolver(
            DSLContext dsl, FilaDeSolicitud fila, String estado, String motivo, ContextoSesion ctx, OffsetDateTime t) {
        if (!roles.resolver(dsl, fila.id(), estado, ctx.usuarioId(), motivo, t)) {
            throw new ErrorDeNegocio(SOLICITUD_YA_RESUELTA, "Otra persona ya resolvio esta solicitud.");
        }
    }

    private void revisada(
            DSLContext dsl,
            FilaDeSolicitud fila,
            UUID afectado,
            String resultado,
            String motivo,
            ContextoSesion ctx,
            OffsetDateTime ahora) {
        bitacora.registrar(
                dsl,
                new HechoDeAcceso(
                        HechoDeAcceso.Accion.SUSPENSION_REVISADA,
                        Optional.of(ctx.usuarioId()),
                        afectado,
                        motivo,
                        ahora,
                        Map.of(
                                "resultado", resultado,
                                "solicitudId", fila.id().toString(),
                                "suspendidaPor", fila.propuestaPor().toString())),
                afectado,
                ctx);
    }

    private static String recortar(String texto, int largo) {
        return texto.length() <= largo ? texto : texto.substring(0, largo);
    }

    /** @param sinOtroSuperusuario ya no queda ninguno que pueda entrar: hay que designar a otro ahora */
    record RevisionDeSuspension(UUID solicitudId, boolean sinOtroSuperusuario) {}
}
