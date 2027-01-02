package bo.aportaya.grupos.aplicacion;

import bo.aportaya.grupos.infraestructura.AdmisionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;

/**
 * El camino directo del organizador (flujo principal 4 de CU-68): una sola transaccion que reserva el cupo,
 * crea al participante pendiente de firma y deja el evento. Las transacciones las abre {@link CU68AceptarIngreso}.
 */
final class OrganizadorDecideIngreso {
    private final Datos datos;
    private final Outbox outbox;

    private final bo.aportaya.grupos.infraestructura.EmparejamientoRepositorio emparejamientos;

    OrganizadorDecideIngreso(
            Datos datos, Outbox outbox, bo.aportaya.grupos.infraestructura.EmparejamientoRepositorio emparejamientos) {
        this.datos = datos;
        this.outbox = outbox;
        this.emparejamientos = emparejamientos;
    }

    /** La cola del organizador: solo PENDIENTES, la mas antigua primero. */
    List<CU68AceptarIngreso.Solicitud> pendientes(UUID grupoId, ContextoSesion ctx) {
        return datos.conContexto(sistema(ctx), dsl -> {
            exigirOrganizador(dsl, grupoId, ctx.usuarioId());
            return dsl.fetch(
                            """
                            SELECT s.id, s.usuario_id, s.cupos_solicitados, s.mensaje, s.puntaje_compatibilidad,
                                   s.estado, s.fecha_solicitud, s.nombre_visible,
                                   s.enlace_grupo_id IS NOT NULL AS por_enlace,
                                   p.decision AS propuesta, COALESCE(p.actor_id = ?, false) AS propuesta_propia
                              FROM grupos.solicitud_ingreso s
                              LEFT JOIN LATERAL (
                                   SELECT d.decision, d.actor_id FROM grupos.decision_ingreso d
                                    WHERE d.solicitud_id = s.id AND d.fase = 'PROPUESTA'
                                    ORDER BY d.revision DESC LIMIT 1) p ON true
                             WHERE s.grupo_id = ? AND s.estado = 'PENDIENTE'
                             ORDER BY s.fecha_solicitud, s.id
                             LIMIT 200
                            """,
                            ctx.usuarioId(),
                            grupoId)
                    .map(r -> new CU68AceptarIngreso.Solicitud(
                            r.get("id", UUID.class),
                            r.get("usuario_id", UUID.class),
                            r.get("cupos_solicitados", Integer.class),
                            r.get("mensaje", String.class),
                            r.get("puntaje_compatibilidad", java.math.BigDecimal.class),
                            r.get("estado", String.class),
                            r.get("fecha_solicitud", OffsetDateTime.class),
                            r.get("nombre_visible", String.class),
                            Boolean.TRUE.equals(r.get("por_enlace", Boolean.class)),
                            r.get("propuesta", String.class),
                            r.get("propuesta_propia", Boolean.class)));
        });
    }

    CU68AceptarIngreso.Resultado decidir(
            UUID solicitudId, boolean aceptar, String motivo, java.math.BigDecimal reputacion, ContextoSesion ctx) {
        return datos.conContexto(sistema(ctx), dsl -> {
            Record s = dsl.fetchOne(
                    "SELECT id, grupo_id, usuario_id, estado FROM grupos.solicitud_ingreso WHERE id = ?", solicitudId);
            if (s == null) {
                throw new ErrorDeNegocio(CodigoError.de(68, 8), "Esa solicitud no existe.");
            }
            UUID grupoId = s.get("grupo_id", UUID.class);
            exigirQuienDecide(dsl, grupoId, s.get("usuario_id", UUID.class), ctx);

            // Todas las decisiones del mismo grupo toman primero esta fila: dos aceptaciones no pueden
            // ocupar el ultimo cupo a la vez.
            dsl.fetchOne("SELECT id FROM grupos.grupo WHERE id = ? FOR UPDATE", grupoId);
            Record vigente =
                    dsl.fetchOne("SELECT estado FROM grupos.solicitud_ingreso WHERE id = ? FOR UPDATE", solicitudId);
            String actual = vigente.get("estado", String.class);
            if (!"PENDIENTE".equals(actual)) {
                // Repetir la MISMA decision es un reintento: se devuelve lo ya resuelto sin mover nada.
                if (("APROBADA".equals(actual) && aceptar) || ("RECHAZADA".equals(actual) && !aceptar)) {
                    Record previo = dsl.fetchOne(
                            """
                            SELECT p.id AS participante_id, c.id AS cupo_id
                              FROM grupos.participante p
                              LEFT JOIN grupos.cupo c ON c.participante_id = p.id
                             WHERE p.grupo_id = ? AND p.usuario_id = ?
                             ORDER BY p.fecha_ingreso DESC LIMIT 1
                            """,
                            grupoId,
                            s.get("usuario_id", UUID.class));
                    return new CU68AceptarIngreso.Resultado(
                            solicitudId,
                            actual,
                            aceptar && previo != null ? previo.get("participante_id", UUID.class) : null,
                            aceptar && previo != null ? previo.get("cupo_id", UUID.class) : null);
                }
                throw new ErrorDeNegocio(CodigoError.de(68, 9), "Esa solicitud ya esta resuelta.");
            }
            if (!aceptar && (motivo == null || motivo.isBlank())) {
                throw new ErrorDeNegocio(CodigoError.de(68, 10), "Para rechazar hay que decir por que.");
            }

            UUID participanteId = null;
            UUID cupoId = null;
            if (aceptar) {
                GrupoAbierto.exigir(dsl, grupoId);
                Record cupo = dsl.fetchOne(
                        """
                        SELECT id FROM grupos.cupo
                         WHERE grupo_id = ? AND estado = 'LIBRE'
                         ORDER BY numero LIMIT 1 FOR UPDATE
                        """,
                        grupoId);
                if (cupo == null) {
                    throw new ErrorDeNegocio(CodigoError.de(68, 4), "Ya no hay cupos libres.");
                }
                // Entre que pidio y que la aceptan pudo entrar a otros grupos: el tope se mira al aceptar.
                emparejamientos.exigirLugarParaParticipar(
                        dsl,
                        s.get("usuario_id", UUID.class),
                        "Esa persona ya participa en el maximo de grupos permitido.");
                cupoId = cupo.get("id", UUID.class);
                participanteId = UUID.randomUUID();
                dsl.execute(
                        """
                        INSERT INTO grupos.participante
                          (id, grupo_id, usuario_id, alias, estado, es_organizador, invitado_por_id,
                           fecha_ingreso, reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                        VALUES (?, ?, ?, (SELECT nombre_visible FROM grupos.solicitud_ingreso WHERE id = ?),
                          'ACEPTADO_PENDIENTE_FIRMA', false,
                          (SELECT id FROM grupos.participante WHERE grupo_id = ? AND usuario_id = ?
                              AND es_organizador LIMIT 1), now(), ?, 0, 0)
                        """,
                        participanteId,
                        grupoId,
                        s.get("usuario_id", UUID.class),
                        solicitudId,
                        grupoId,
                        ctx.usuarioId(),
                        reputacion);
                dsl.execute(
                        """
                        UPDATE grupos.cupo SET participante_id = ?, estado = 'RESERVADO', asignado_en = now()
                         WHERE id = ? AND estado = 'LIBRE'
                        """,
                        participanteId,
                        cupoId);
                dsl.execute("UPDATE grupos.grupo SET cupos_ocupados = cupos_ocupados + 1 WHERE id = ?", grupoId);
            }

            String estado = aceptar ? "APROBADA" : "RECHAZADA";
            dsl.execute(
                    """
                    UPDATE grupos.solicitud_ingreso
                       SET estado = ?, revisada_por = ?, fecha_resolucion = now()
                     WHERE id = ? AND estado = 'PENDIENTE'
                    """,
                    estado,
                    ctx.usuarioId(),
                    solicitudId);

            Map<String, Object> carga = new java.util.HashMap<>();
            carga.put("solicitudId", solicitudId.toString());
            carga.put("grupoId", grupoId.toString());
            carga.put("grupoNombre", AdmisionRepositorio.nombreDelGrupo(dsl, grupoId));
            carga.put("usuarioId", s.get("usuario_id", UUID.class).toString());
            carga.put("decision", estado);
            if (participanteId != null) {
                carga.put("participanteId", participanteId.toString());
            }
            if (motivo != null && !motivo.isBlank()) {
                carga.put("motivo", motivo);
            }
            outbox.emitir(
                    dsl,
                    new EventoDominio(
                            aceptar ? "grupos.ingreso_aceptado" : "grupos.ingreso_rechazado",
                            "solicitud_ingreso",
                            solicitudId,
                            carga,
                            UUID.fromString(ctx.traza().id())));
            return new CU68AceptarIngreso.Resultado(solicitudId, estado, participanteId, cupoId);
        });
    }

    /** Quien pidio entrar, para consultar su reputacion FUERA de la transaccion de decidir (invariante 6). */
    UUID solicitante(UUID solicitudId, ContextoSesion ctx) {
        return datos.conContexto(sistema(ctx), dsl -> {
            Record s =
                    dsl.fetchOne("SELECT grupo_id, usuario_id FROM grupos.solicitud_ingreso WHERE id = ?", solicitudId);
            if (s == null) {
                throw new ErrorDeNegocio(CodigoError.de(68, 8), "Esa solicitud no existe.");
            }
            exigirQuienDecide(dsl, s.get("grupo_id", UUID.class), s.get("usuario_id", UUID.class), ctx);
            return s.get("usuario_id", UUID.class);
        });
    }

    /**
     * Decide el organizador del grupo o backoffice. Backoffice entra por esta puerta cuando la admision humana no es
     * obligatoria: sin propuesta del organizador no hay expediente que resolver ({@code ck_decision_ingreso_propuesta}),
     * y sin esto la solicitud quedaba sin nadie que pudiera decidirla desde el backoffice. Nadie decide su propia
     * solicitud, tenga el rol que tenga, y backoffice no decide sobre un grupo en el que participa u organiza.
     */
    private static void exigirQuienDecide(DSLContext dsl, UUID grupoId, UUID solicitante, ContextoSesion ctx) {
        if (solicitante.equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(CodigoError.de(68, 8), "Esa solicitud no existe.");
        }
        if ("BACKOFFICE".equals(ctx.rol())) {
            exigirAjenoAlGrupo(dsl, grupoId, ctx.usuarioId());
            return;
        }
        exigirOrganizador(dsl, grupoId, ctx.usuarioId());
    }

    /** Quien resuelve por la plataforma no es parte del grupo: no elige con quien comparte su propia plata. */
    static void exigirAjenoAlGrupo(DSLContext dsl, UUID grupoId, UUID usuarioId) {
        if (AdmisionRepositorio.perteneceAlGrupo(dsl, grupoId, usuarioId)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(68, 17),
                    "Participás en este grupo o pediste entrar: tiene que resolverla otra persona.");
        }
    }

    /** Solo el organizador del grupo decide: el permiso global no alcanza (BOLA). */
    private static void exigirOrganizador(DSLContext dsl, UUID grupoId, UUID usuarioId) {
        boolean esOrganizador = Boolean.TRUE.equals(dsl.fetchOne(
                        """
                        SELECT EXISTS (SELECT 1 FROM grupos.participante
                                        WHERE grupo_id = ? AND usuario_id = ? AND es_organizador
                                          AND estado NOT IN ('RETIRADO','EXPULSADO','REEMPLAZADO')) AS ok
                        """,
                        grupoId,
                        usuarioId)
                .get("ok", Boolean.class));
        if (!esOrganizador) {
            throw new ErrorDeNegocio(CodigoError.de(68, 8), "Esa solicitud no existe.");
        }
    }

    private static ContextoSesion sistema(ContextoSesion ctx) {
        return ContextoSesion.deSistema(ctx.usuarioId(), new Traza(ctx.traza().id()));
    }
}
