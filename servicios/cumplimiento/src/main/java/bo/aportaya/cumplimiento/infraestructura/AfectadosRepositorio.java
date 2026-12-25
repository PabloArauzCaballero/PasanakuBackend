package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.ConteoDeAvisos;
import bo.aportaya.cumplimiento.dominio.PersonaAfectada;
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
            SELECT count(*) FILTER (WHERE l.estado = 'CONFIRMADA')::int AS afectados,
                   count(t.avisado_en)::int AS avisados,
                   count(*) FILTER (WHERE l.estado = 'CONFIRMADA' AND t.avisado_en IS NULL
                                      AND l.resuelta_en < ?::timestamptz)::int AS sin_entregar,
                   count(*) FILTER (WHERE l.estado = 'CARGADA')::int AS por_confirmar
              FROM cumplimiento.titular_afectado t
              JOIN cumplimiento.lista_afectados_incidente l ON l.id = t.lista_afectados_incidente_id
             WHERE t.incidente_seguridad_id = i.id AND NOT t.descartado""";

    public record Lista(UUID id, int cantidad, UUID cargadaPor, OffsetDateTime cargadaEn) {}

    /** Si alguien no existe, se repite o ya estaba, o si hay otra lista por confirmar, la base lo rechaza entero. */
    public UUID cargar(
            DSLContext dsl, UUID incidenteId, Collection<UUID> usuarios, UUID cargadaPor, OffsetDateTime ahora) {
        UUID lista = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO cumplimiento.lista_afectados_incidente
                    (id, incidente_seguridad_id, estado, cantidad, cargada_por, cargada_en)
                VALUES (?, ?, 'CARGADA', ?, ?, ?::timestamptz)""",
                lista,
                incidenteId,
                usuarios.size(),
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
                        SELECT id, cantidad, cargada_por, cargada_en FROM cumplimiento.lista_afectados_incidente
                         WHERE incidente_seguridad_id = ? AND estado = 'CARGADA'""",
                        incidenteId)
                .map(f -> new Lista(
                        f.get("id", UUID.class),
                        f.get("cantidad", Integer.class),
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
                f.get("afectados", Integer.class),
                f.get("avisados", Integer.class),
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
                        SELECT s.usuario_id, s.avisado_en FROM (
                          SELECT t.usuario_id, t.avisado_en,
                                 CASE WHEN l.estado = 'CARGADA' THEN 'POR_CONFIRMAR'
                                      WHEN t.avisado_en IS NOT NULL THEN 'AVISADO'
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
                        Optional.ofNullable(f.get("avisado_en", OffsetDateTime.class))));
    }
}
