package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.dominio.SustitucionDeAdministrador;
import bo.aportaya.grupos.infraestructura.SolicitudDeSustitucionRepositorio;
import bo.aportaya.grupos.infraestructura.SustitucionRepositorio;
import bo.aportaya.grupos.infraestructura.SustitucionRepositorio.Participante;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sustitución del administrador de un grupo por decisión de backoffice (continuidad tras una revocación o
 * suspensión de su habilitación). Son dos personas: una la pide ({@link PedirSustitucion}) y otra la aprueba (R-GRP-23).
 *
 * <p>Cambia quién administra; NO toca las obligaciones: el administrador saliente sigue siendo participante con
 * sus cupos, sus aportes y sus deudas, y eso queda identificado en el registro. Retirarlo del grupo es otro acto
 * (CU-65) con su propio debido proceso. El registro es append-only y repetir la aprobación devuelve el original. Que el
 * entrante tenga la identidad verificada lo comprueba quien llama, fuera de la transacción.
 */
@Service
public class SustituirAdministrador {
    private final Datos datos;
    private final SustitucionRepositorio sustituciones;
    private final SolicitudDeSustitucionRepositorio pedidos;
    private final Outbox outbox;
    private final Reloj reloj;

    public SustituirAdministrador(
            Datos datos,
            SustitucionRepositorio sustituciones,
            SolicitudDeSustitucionRepositorio pedidos,
            Outbox outbox,
            Reloj reloj) {
        this.datos = datos;
        this.sustituciones = sustituciones;
        this.pedidos = pedidos;
        this.outbox = outbox;
        this.reloj = reloj;
    }

    /** La segunda persona: aplica lo que se pidió, si desde entonces el grupo no cambió de administrador. */
    @Transactional
    public SustitucionDeAdministrador aprobar(UUID grupoId, UUID pedidoId, ContextoSesion ctx) {
        exigirBackoffice(ctx);
        return datos.conContexto(ctx, dsl -> {
            sustituciones.bloquearGrupo(dsl, grupoId);
            var pedido = deOtraPersona(pedidos, dsl, grupoId, pedidoId, ctx);
            var previa = sustituciones.porClave(dsl, pedidoId);
            if (previa.isPresent()) {
                return previa.filter(p -> p.actorId().equals(ctx.usuarioId()))
                        .orElseThrow(SustituirAdministrador::noPendiente);
            }
            if (pedido.vencioAl(reloj.ahora().atOffset(ZoneOffset.UTC))) {
                throw vencido();
            }
            var saliente = vigente(sustituciones, dsl, grupoId);
            if (!saliente.id().equals(pedido.salienteParticipanteId())
                    || sustituciones.huboDesde(dsl, grupoId, pedido.solicitadaEn())) {
                throw noPendiente();
            }
            var entrante = sustituciones
                    .participante(dsl, pedido.entranteParticipanteId())
                    .flatMap(p -> sustituciones.participanteActivo(dsl, grupoId, p.usuarioId()))
                    .orElseThrow(SustituirAdministrador::entranteNoActivo);
            return cambiar(dsl, grupoId, pedidoId, pedido.motivo(), saliente, entrante, ctx);
        });
    }

    /**
     * La misma sustitucion, pedida por el PROCESO (no por una persona) cuando el interruptor
     * {@code aportaya.grupos.sustitucion.automatica} esta activo. Solo la invoca {@link SustitucionAutomatica}. Mismas
     * reglas y mismo registro append-only: el actor queda identificado como el proceso.
     */
    @Transactional
    public SustitucionDeAdministrador ejecutarAutomatica(Entrada entrada, ContextoSesion ctx) {
        if (!ctx.esSistema()) {
            throw error(8, "La sustitucion automatica solo la pide el proceso del sistema.");
        }
        exigirCompleta(entrada);
        return datos.conContexto(ctx, dsl -> {
            sustituciones.bloquearGrupo(dsl, entrada.grupoId());
            var previa = sustituciones.porClave(dsl, entrada.clave());
            if (previa.isPresent()) {
                var p = previa.get();
                var entrante =
                        sustituciones.participanteActivo(dsl, entrada.grupoId(), entrada.nuevoAdministradorUsuarioId());
                // Reintento: igual grupo, actor, motivo y entrante. (El entrante ya es el administrador vigente.)
                boolean igual = p.grupoId().equals(entrada.grupoId())
                        && p.actorId().equals(ctx.usuarioId())
                        && p.motivo().equals(entrada.motivo())
                        && entrante.map(e -> e.id().equals(p.entranteParticipanteId()))
                                .orElse(false);
                if (!igual) throw error(9, "La clave de idempotencia pertenece a otra sustitucion.");
                return p;
            }
            var saliente = vigente(sustituciones, dsl, entrada.grupoId());
            var entrante = sustituciones
                    .participanteActivo(dsl, entrada.grupoId(), entrada.nuevoAdministradorUsuarioId())
                    .orElseThrow(SustituirAdministrador::entranteNoActivo);
            return cambiar(dsl, entrada.grupoId(), entrada.clave(), entrada.motivo(), saliente, entrante, ctx);
        });
    }

    private SustitucionDeAdministrador cambiar(
            DSLContext dsl,
            UUID grupoId,
            UUID clave,
            String motivo,
            Participante saliente,
            Participante entrante,
            ContextoSesion ctx) {
        exigirAdmisible(saliente, entrante, ctx);
        String obligaciones = sustituciones.obligacionesDe(dsl, saliente.id());
        sustituciones.marcarAdministrador(dsl, saliente.id(), false);
        sustituciones.marcarAdministrador(dsl, entrante.id(), true);
        OffsetDateTime ahora = reloj.ahora().truncatedTo(ChronoUnit.MICROS).atOffset(ZoneOffset.UTC);
        var registro = new SustitucionDeAdministrador(
                UUID.randomUUID(),
                grupoId,
                saliente.id(),
                entrante.id(),
                clave,
                motivo,
                ctx.usuarioId(),
                obligaciones,
                ahora,
                UUID.fromString(ctx.traza().id()));
        sustituciones.guardar(dsl, registro);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        "grupos.administrador_sustituido",
                        "grupo",
                        grupoId,
                        Map.of(
                                "sustitucionId", registro.id().toString(),
                                "salienteParticipanteId", saliente.id().toString(),
                                "entranteParticipanteId", entrante.id().toString()),
                        registro.correlacionId()));
        return registro;
    }

    static void exigirBackoffice(ContextoSesion ctx) {
        if (!"BACKOFFICE".equals(ctx.rol()) && !"ADMIN_PLATAFORMA".equals(ctx.rol())) {
            throw error(8, "Solo backoffice sustituye al administrador de un grupo.");
        }
    }

    static void exigirCompleta(Entrada entrada) {
        if (entrada.clave() == null
                || entrada.grupoId() == null
                || entrada.nuevoAdministradorUsuarioId() == null
                || entrada.motivo() == null
                || entrada.motivo().isBlank()
                || entrada.motivo().length() > 1000) {
            throw error(8, "La sustitucion requiere clave, grupo, nuevo administrador y motivo.");
        }
    }

    static Participante vigente(SustitucionRepositorio sustituciones, DSLContext dsl, UUID grupoId) {
        var vigentes = sustituciones.administradoresVigentes(dsl, grupoId);
        if (vigentes.size() != 1) {
            throw error(10, "El grupo debe tener exactamente un administrador vigente para poder sustituirlo.");
        }
        return vigentes.get(0);
    }

    static void exigirAdmisible(Participante saliente, Participante entrante, ContextoSesion ctx) {
        if (entrante.id().equals(saliente.id())) {
            throw error(12, "Esa persona ya es la administradora del grupo.");
        }
        if (entrante.usuarioId().equals(ctx.usuarioId())) {
            throw conflicto();
        }
    }

    static PedidoDeSustitucion deOtraPersona(
            SolicitudDeSustitucionRepositorio pedidos, DSLContext dsl, UUID grupoId, UUID id, ContextoSesion ctx) {
        var pedido = pedidos.porId(dsl, grupoId, id).orElseThrow(SustituirAdministrador::noPendiente);
        if (pedido.solicitadaPor().equals(ctx.usuarioId())) {
            throw error(18, "Lo tiene que decidir otra persona que quien lo pidio.");
        }
        if (pedido.rechazadaPor().isPresent()) {
            throw noPendiente();
        }
        return pedido;
    }

    static ErrorDeNegocio entranteNoActivo() {
        return error(11, "El nuevo administrador debe ser participante activo del grupo.");
    }

    static ErrorDeNegocio conflicto() {
        return error(13, "Quien decide la sustitucion no puede ser quien queda como administrador.");
    }

    static ErrorDeNegocio noPendiente() {
        return error(19, "Ese pedido ya no espera una decision.");
    }

    static ErrorDeNegocio vencido() {
        return error(20, "Ese pedido vencio. Se puede volver a pedir.");
    }

    static ErrorDeNegocio error(int numero, String mensaje) {
        return new ErrorDeNegocio(CodigoError.de(68, numero), mensaje);
    }

    public record Entrada(UUID grupoId, UUID nuevoAdministradorUsuarioId, UUID clave, String motivo) {}
}
