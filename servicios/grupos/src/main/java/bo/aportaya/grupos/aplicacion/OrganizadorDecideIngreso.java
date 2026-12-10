package bo.aportaya.grupos.aplicacion;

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
import java.util.Optional;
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
                            SELECT id, usuario_id, cupos_solicitados, mensaje, puntaje_compatibilidad,
                                   estado, fecha_solicitud, nombre_visible, enlace_grupo_id IS NOT NULL AS por_enlace
                              FROM grupos.solicitud_ingreso
                             WHERE grupo_id = ? AND estado = 'PENDIENTE'
                             ORDER BY fecha_solicitud, id
                             LIMIT 200
                            """,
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
                            Boolean.TRUE.equals(r.get("por_enlace", Boolean.class))));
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
            exigirQuienDecide(dsl, s.get("grupo_id", UUID.class), s.get("usuario_id", UUID.class), ctx);
            return resolver(dsl, s, aceptar, motivo, reputacion, ctx.usuarioId(), false, ctx);
        });
    }

    /**
     * H2.S1.M8 (supuesto a confirmar con Pablo): la admision no la decide una persona. Quien llega con una invitacion
     * valida (token de un solo uso, vencimiento, KYC, restriccion, etapa y cupos ya comprobados ANTES de consumirla) entra
     * solo: la solicitud se resuelve por el SISTEMA ({@code revisada_por} nula; el evento sale igual). Si en la carrera
     * entre la comprobacion y la escritura el grupo se llena, inicia o la persona llega al tope de grupos, la solicitud se
     * RECHAZA por sistema con su motivo: no queda pendiente de nadie. Repetir devuelve lo ya resuelto.
     */
    CU68AceptarIngreso.Resultado admitirPorSistema(
            UUID solicitudId, java.math.BigDecimal reputacion, ContextoSesion ctx) {
        return datos.conContexto(sistema(ctx), dsl -> {
            Record s = dsl.fetchOne(
                    "SELECT id, grupo_id, usuario_id, estado FROM grupos.solicitud_ingreso WHERE id = ?", solicitudId);
            if (s == null || !ctx.usuarioId().equals(s.get("usuario_id", UUID.class))) {
                throw new ErrorDeNegocio(CodigoError.de(68, 8), "Esa solicitud no existe.");
            }
            return resolver(
                    dsl, s, true, "Admision automatica: cumple los requisitos del grupo.", reputacion, null, true, ctx);
        });
    }

    /** Si la solicitud sigue PENDIENTE (lectura con rol de sistema; solo la de quien llama). */
    boolean pendiente(UUID solicitudId, ContextoSesion ctx) {
        return datos.conContexto(
                sistema(ctx),
                dsl -> Boolean.TRUE.equals(dsl.fetchOne(
                                """
                        SELECT EXISTS (SELECT 1 FROM grupos.solicitud_ingreso
                                        WHERE id = ? AND usuario_id = ? AND estado = 'PENDIENTE') AS ok
                        """,
                                solicitudId,
                                ctx.usuarioId())
                        .get("ok", Boolean.class)));
    }

    private CU68AceptarIngreso.Resultado resolver(
            DSLContext dsl,
            Record s,
            boolean aceptar,
            String motivo,
            java.math.BigDecimal reputacion,
            UUID actor,
            boolean porSistema,
            ContextoSesion ctx) {
        UUID solicitudId = s.get("id", UUID.class);
        UUID grupoId = s.get("grupo_id", UUID.class);

        // Todas las decisiones del mismo grupo toman primero esta fila: dos aceptaciones no pueden
        // ocupar el ultimo cupo a la vez.
        dsl.fetchOne("SELECT id FROM grupos.grupo WHERE id = ? FOR UPDATE", grupoId);
        Record vigente =
                dsl.fetchOne("SELECT estado FROM grupos.solicitud_ingreso WHERE id = ? FOR UPDATE", solicitudId);
        String actual = vigente.get("estado", String.class);
        if (!"PENDIENTE".equals(actual)) {
            // Repetir la MISMA decision es un reintento: se devuelve lo ya resuelto sin mover nada.
            if (porSistema || ("APROBADA".equals(actual) && aceptar) || ("RECHAZADA".equals(actual) && !aceptar)) {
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
                        "APROBADA".equals(actual) && previo != null ? previo.get("participante_id", UUID.class) : null,
                        "APROBADA".equals(actual) && previo != null ? previo.get("cupo_id", UUID.class) : null);
            }
            throw new ErrorDeNegocio(CodigoError.de(68, 9), "Esa solicitud ya esta resuelta.");
        }
        if (!aceptar && (motivo == null || motivo.isBlank())) {
            throw new ErrorDeNegocio(CodigoError.de(68, 10), "Para rechazar hay que decir por que.");
        }

        UUID participanteId = null;
        UUID cupoId = null;
        if (aceptar) {
            // Solo el sistema convierte un impedimento de la carrera (cupo agotado, grupo iniciado, tope de grupos) en
            // un
            // rechazo con motivo; una persona que decide recibe el error y vuelve a decidir.
            Optional<ErrorDeNegocio> impedimento =
                    impedimentoParaAdmitir(dsl, grupoId, s.get("usuario_id", UUID.class));
            if (impedimento.isPresent() && !porSistema) throw impedimento.get();
            if (impedimento.isPresent()) {
                aceptar = false;
                motivo = impedimento.get().getMessage();
            }
        }
        if (aceptar) {
            Record cupo = dsl.fetchOne(
                    """
                    SELECT id FROM grupos.cupo
                     WHERE grupo_id = ? AND estado = 'LIBRE'
                     ORDER BY numero LIMIT 1 FOR UPDATE
                    """,
                    grupoId);
            cupoId = cupo.get("id", UUID.class);
            participanteId = UUID.randomUUID();
            dsl.execute(
                    """
                    INSERT INTO grupos.participante
                      (id, grupo_id, usuario_id, alias, estado, es_organizador, invitado_por_id,
                       fecha_ingreso, reputacion_al_ingresar, aportes_realizados, aportes_en_mora)
                    VALUES (?, ?, ?, (SELECT nombre_visible FROM grupos.solicitud_ingreso WHERE id = ?),
                      'ACEPTADO_PENDIENTE_FIRMA', false,
                      (SELECT id FROM grupos.participante WHERE grupo_id = ? AND es_organizador
                          AND estado NOT IN ('RETIRADO','EXPULSADO','REEMPLAZADO') LIMIT 1), now(), ?, 0, 0)
                    """,
                    participanteId,
                    grupoId,
                    s.get("usuario_id", UUID.class),
                    solicitudId,
                    grupoId,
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
                actor,
                solicitudId);

        Map<String, Object> carga = new java.util.HashMap<>();
        carga.put("solicitudId", solicitudId.toString());
        carga.put("grupoId", grupoId.toString());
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
    }

    /** Lo que impide ocupar un cupo ahora mismo (con la fila del grupo ya tomada), si algo lo impide. */
    private Optional<ErrorDeNegocio> impedimentoParaAdmitir(DSLContext dsl, UUID grupoId, UUID usuarioId) {
        try {
            GrupoAbierto.exigir(dsl, grupoId);
            if (dsl.fetchOne("SELECT 1 FROM grupos.cupo WHERE grupo_id = ? AND estado = 'LIBRE' LIMIT 1", grupoId)
                    == null) {
                return Optional.of(new ErrorDeNegocio(CodigoError.de(68, 4), "Ya no hay cupos libres."));
            }
            // Entre que pidio y que la aceptan pudo entrar a otros grupos: el tope se mira al aceptar.
            emparejamientos.exigirLugarParaParticipar(
                    dsl, usuarioId, "Esa persona ya participa en el maximo de grupos permitido.");
            return Optional.empty();
        } catch (ErrorDeNegocio impedimento) {
            return Optional.of(impedimento);
        }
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
     * solicitud, tenga el rol que tenga.
     */
    private static void exigirQuienDecide(DSLContext dsl, UUID grupoId, UUID solicitante, ContextoSesion ctx) {
        if (solicitante.equals(ctx.usuarioId())) {
            throw new ErrorDeNegocio(CodigoError.de(68, 8), "Esa solicitud no existe.");
        }
        if ("ADMIN_PLATAFORMA".equals(ctx.rol()) || "BACKOFFICE".equals(ctx.rol())) {
            return;
        }
        exigirOrganizador(dsl, grupoId, ctx.usuarioId());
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
