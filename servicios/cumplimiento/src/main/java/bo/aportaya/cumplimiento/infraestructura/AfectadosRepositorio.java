package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.AlcanceDelIncidente;
import bo.aportaya.cumplimiento.dominio.AvisoPorOtroMedio;
import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos;
import bo.aportaya.cumplimiento.dominio.PersonaAfectada;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** A quienes afecto un incidente y a quienes les llego el aviso (R-SEG-21). Solo identificadores de persona. */
@Component
public class AfectadosRepositorio {

    /** El conteo de un incidente {@code i}; el parametro es desde cuando una lista sin constancia deja de estar en camino. */
    static final String CONTEO =
            """
            SELECT cumplimiento.fn_seg_afectados_declarados(i.id) AS declarados, count(*) FILTER (WHERE l.estado = 'CONFIRMADA')::int AS afectados,
                   count(t.avisado_en)::int AS avisados,
                   count(*) FILTER (WHERE t.avisado_en IS NULL AND t.avisado_a_mano_en IS NOT NULL)::int AS por_otro_medio,
                   count(*) FILTER (WHERE l.estado = 'CONFIRMADA' AND t.avisado_en IS NULL AND t.avisado_a_mano_en IS NULL
                                      AND l.resuelta_en < ?::timestamptz)::int AS sin_entregar,
                   count(*) FILTER (WHERE l.estado = 'CARGADA')::int AS por_confirmar
              FROM cumplimiento.titular_afectado t
              JOIN cumplimiento.lista_afectados_incidente l ON l.id = t.lista_afectados_incidente_id
             WHERE t.incidente_seguridad_id = i.id AND NOT t.descartado""";

    public record Lista(
            UUID id, int cantidad, AlcanceDelIncidente alcance, UUID cargadaPor, OffsetDateTime cargadaEn) {}

    /** Si alguien no existe, se repite o ya estaba, o si hay otra lista por confirmar, la base lo rechaza entero. */
    public UUID cargar(
            DSLContext dsl,
            UUID incidenteId,
            Collection<UUID> usuarios,
            AlcanceDelIncidente alcance,
            UUID cargadaPor,
            OffsetDateTime ahora) {
        UUID lista = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO cumplimiento.lista_afectados_incidente
                    (id, incidente_seguridad_id, estado, cantidad, tipos_de_dato, datos_desde, cargada_por, cargada_en)
                VALUES (?, ?, 'CARGADA', ?, ?, ?::date, ?, ?::timestamptz)""",
                lista,
                incidenteId,
                usuarios.size(),
                String.join(",", alcance.tiposDeDato()),
                alcance.desde().orElse(null),
                cargadaPor,
                ahora);
        dsl.execute(
                """
                INSERT INTO cumplimiento.titular_afectado
                    (lista_afectados_incidente_id, incidente_seguridad_id, usuario_id, descartado)
                SELECT ?, ?, u, false FROM unnest(?::uuid[]) AS u""",
                lista,
                incidenteId,
                usuarios.toArray(UUID[]::new));
        return lista;
    }

    public Optional<Lista> porConfirmar(DSLContext dsl, UUID incidenteId) {
        return dsl.fetchOptional(
                        """
                        SELECT id, cantidad, tipos_de_dato, datos_desde, cargada_por, cargada_en
                          FROM cumplimiento.lista_afectados_incidente
                         WHERE incidente_seguridad_id = ? AND estado = 'CARGADA'""",
                        incidenteId)
                .map(f -> new Lista(
                        f.get("id", UUID.class),
                        f.get("cantidad", Integer.class),
                        new AlcanceDelIncidente(
                                List.of(f.get("tipos_de_dato", String.class).split(",")),
                                Optional.ofNullable(f.get("datos_desde", LocalDate.class))),
                        f.get("cargada_por", UUID.class),
                        f.get("cargada_en", OffsetDateTime.class)));
    }

    /** {@code false} si otra persona ya la resolvio: la precondicion va en la escritura. */
    public boolean resolver(DSLContext dsl, UUID listaId, String estado, UUID resueltaPor, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.lista_afectados_incidente SET estado = ?, resuelta_por = ?, resuelta_en = ?::timestamptz
                         WHERE id = ? AND estado = 'CARGADA'""",
                        estado,
                        resueltaPor,
                        ahora,
                        listaId)
                == 1;
    }

    /** Quedan como constancia de lo que se cargo, y las mismas personas pueden ir en la lista corregida. */
    public void descartar(DSLContext dsl, UUID listaId) {
        dsl.execute(
                "UPDATE cumplimiento.titular_afectado SET descartado = true WHERE lista_afectados_incidente_id = ?",
                listaId);
    }

    public List<UUID> personasDe(DSLContext dsl, UUID listaId) {
        return dsl.fetch(
                        """
                        SELECT usuario_id FROM cumplimiento.titular_afectado
                         WHERE lista_afectados_incidente_id = ? ORDER BY usuario_id""",
                        listaId)
                .map(f -> f.get("usuario_id", UUID.class));
    }

    /** La primera constancia vale; repetida no cambia nada. {@code false} si no era una novedad. */
    public boolean anotarAviso(DSLContext dsl, UUID incidenteId, UUID usuarioId, OffsetDateTime cuando) {
        return dsl.execute(
                        """
                        UPDATE cumplimiento.titular_afectado SET avisado_en = ?::timestamptz
                         WHERE incidente_seguridad_id = ? AND usuario_id = ? AND NOT descartado AND avisado_en IS NULL""",
                        cuando,
                        incidenteId,
                        usuarioId)
                == 1;
    }

    /** La fila de esa persona; vacio si no figura «no le llego»: sigue en camino, ya consta avisada o no esta en una lista confirmada. */
    public Optional<UUID> anotarAvisoAMano(
            DSLContext dsl,
            UUID incidenteId,
            UUID usuarioId,
            AvisoPorOtroMedio aviso,
            UUID quien,
            OffsetDateTime esperaHasta) {
        return dsl.fetchOptional(
                        """
                        UPDATE cumplimiento.titular_afectado t
                           SET avisado_a_mano_en = ?::timestamptz, avisado_a_mano_por = ?, avisado_a_mano_medio = ?
                          FROM cumplimiento.lista_afectados_incidente l
                         WHERE l.id = t.lista_afectados_incidente_id AND l.estado = 'CONFIRMADA'
                           AND t.incidente_seguridad_id = ? AND t.usuario_id = ?
                           AND t.avisado_en IS NULL AND t.avisado_a_mano_en IS NULL AND l.resuelta_en < ?::timestamptz
                        RETURNING t.id""",
                        aviso.cuando(),
                        quien,
                        aviso.medio(),
                        incidenteId,
                        usuarioId,
                        esperaHasta)
                .map(f -> f.get("id", UUID.class));
    }

    /** Si esa persona del equipo registro avisos por otro medio que todavia cuentan. */
    public boolean avisoAMano(DSLContext dsl, UUID incidenteId, UUID quien) {
        return dsl.fetchOptional(
                        """
                        SELECT 1 FROM cumplimiento.titular_afectado
                         WHERE incidente_seguridad_id = ? AND NOT descartado AND avisado_en IS NULL
                           AND avisado_a_mano_por = ? LIMIT 1""",
                        incidenteId,
                        quien)
                .isPresent();
    }

    /** Si la persona figura en una lista confirmada de ese incidente. */
    public boolean esAfectado(DSLContext dsl, UUID incidenteId, UUID usuarioId) {
        return dsl.fetchOptional(
                        """
                        SELECT 1 FROM cumplimiento.titular_afectado t
                          JOIN cumplimiento.lista_afectados_incidente l ON l.id = t.lista_afectados_incidente_id
                         WHERE t.incidente_seguridad_id = ? AND t.usuario_id = ? AND l.estado = 'CONFIRMADA'""",
                        incidenteId,
                        usuarioId)
                .isPresent();
    }

    public ConteoDeAvisos contar(DSLContext dsl, UUID incidenteId, OffsetDateTime esperaHasta) {
        return conteo(dsl.fetchOne(
                "SELECT c.* FROM cumplimiento.incidente_seguridad i, LATERAL (%s) c WHERE i.id = ?".formatted(CONTEO),
                esperaHasta,
                incidenteId));
    }

    static ConteoDeAvisos conteo(Record f) {
        return new ConteoDeAvisos(
                f.get("declarados", Integer.class),
                f.get("afectados", Integer.class),
                f.get("avisados", Integer.class),
                f.get("por_otro_medio", Integer.class),
                f.get("sin_entregar", Integer.class),
                f.get("por_confirmar", Integer.class));
    }

    /** Pagina por identificador de persona, estable aunque entre una constancia en el medio. */
    public List<PersonaAfectada> personas(
            DSLContext dsl,
            UUID incidenteId,
            String situacion,
            OffsetDateTime esperaHasta,
            UUID despuesDe,
            int limite) {
        return dsl.fetch(
                        """
                        SELECT s.* FROM (
                          SELECT t.usuario_id, t.avisado_en, t.avisado_a_mano_en, t.avisado_a_mano_medio,
                                 CASE WHEN l.estado = 'CARGADA' THEN 'POR_CONFIRMAR'
                                      WHEN t.avisado_en IS NOT NULL THEN 'AVISADO'
                                      WHEN t.avisado_a_mano_en IS NOT NULL THEN 'POR_OTRO_MEDIO'
                                      WHEN l.resuelta_en < ?::timestamptz THEN 'SIN_ENTREGAR'
                                      ELSE 'EN_CAMINO' END AS situacion
                            FROM cumplimiento.titular_afectado t
                            JOIN cumplimiento.lista_afectados_incidente l ON l.id = t.lista_afectados_incidente_id
                           WHERE t.incidente_seguridad_id = ? AND NOT t.descartado) s
                         WHERE s.situacion = ? AND (?::uuid IS NULL OR s.usuario_id > ?::uuid)
                         ORDER BY s.usuario_id LIMIT ?""",
                        esperaHasta,
                        incidenteId,
                        situacion,
                        despuesDe,
                        despuesDe,
                        limite)
                .map(f -> new PersonaAfectada(
                        f.get("usuario_id", UUID.class),
                        Optional.ofNullable(f.get("avisado_en", OffsetDateTime.class)),
                        Optional.ofNullable(f.get("avisado_a_mano_en", OffsetDateTime.class))
                                .map(en -> new AvisoPorOtroMedio(f.get("avisado_a_mano_medio", String.class), en))));
    }
}
