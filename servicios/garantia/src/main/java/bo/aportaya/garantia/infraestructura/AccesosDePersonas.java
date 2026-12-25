package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.CambioDeAcceso;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * {@code acceso_de_persona} (R-GAR-22): desde cuando puede entrar cada persona a su cuenta. Solo altas. Que frena un plazo
 * lo decide {@code fn_gar_frenos}, la misma que usa la base para no dejar restringir.
 */
public class AccesosDePersonas {

    /** Los cambios de una misma persona se atienden de a uno. */
    public void bloquear(DSLContext dsl, UUID usuarioId) {
        dsl.execute(
                "SELECT pg_advisory_xact_lock(hashtextextended(?, 0::bigint))",
                "garantia.acceso_de_persona|" + usuarioId);
    }

    /** {@code false} si ese cambio ya estaba (identidad lo repite todos los dias). */
    public boolean registrar(DSLContext dsl, CambioDeAcceso c, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO garantia.acceso_de_persona (usuario_id, acceso, desde, evento_id, registrada_en)
                        VALUES (?, ?, ?::timestamptz, ?, ?::timestamptz) ON CONFLICT DO NOTHING
                        """,
                        c.usuarioId(),
                        c.acceso().name(),
                        c.desde(),
                        c.eventoId(),
                        ahora)
                == 1;
    }

    /** Un periodo en que el plazo no corrio. {@code hasta} vacio: sigue frenado. */
    public record Freno(OffsetDateTime desde, Optional<OffsetDateTime> hasta, String porque) {

        public boolean sinAcceso() {
            return "SIN_ACCESO".equals(porque);
        }
    }

    /** El ultimo de ese expediente. Vacio: su plazo nunca se freno. */
    public Optional<Freno> ultimoFreno(DSLContext dsl, UUID expedienteId) {
        return dsl.fetchOptional(
                        """
                        SELECT f.desde, NULLIF(f.hasta, 'infinity') AS hasta, f.porque
                          FROM garantia.fn_gar_frenos(?) f ORDER BY f.desde DESC LIMIT 1
                        """,
                        expedienteId)
                .map(f -> new Freno(
                        f.get("desde", OffsetDateTime.class),
                        Optional.ofNullable(f.get("hasta", OffsetDateTime.class)),
                        f.get("porque", String.class)));
    }

    /** Cuando se corto un plazo que venia corriendo, y hasta cuando iba. */
    public record Pausa(OffsetDateTime desde, OffsetDateTime limite) {}

    /**
     * La del ultimo plazo de ese tipo que llego a correr, si desde que se corto solo hubo suspensiones: entonces sigue con lo
     * que le quedaba. Vacio: nunca corrio, o en el medio la persona no pudo entrar, y empieza entero.
     */
    public Optional<Pausa> pausa(DSLContext dsl, UUID expedienteId, Tipo tipo) {
        return dsl.fetchOptional(
                        """
                        WITH frenos AS MATERIALIZED (SELECT * FROM garantia.fn_gar_frenos(?)),
                        cortadas AS (
                          SELECT c.limite, (SELECT min(f.desde) FROM frenos f
                                             WHERE f.desde > c.guardado_en AND f.desde < c.limite) AS corte
                            FROM garantia.constancia_aviso_expediente c
                           WHERE c.registro_id = ? AND c.tipo = ?
                             AND NOT EXISTS (SELECT 1 FROM frenos f
                                              WHERE f.desde <= c.guardado_en AND f.hasta > c.guardado_en)),
                        ultima AS (
                          SELECT corte, limite FROM cortadas WHERE corte IS NOT NULL ORDER BY corte DESC, limite DESC LIMIT 1)
                        SELECT u.corte, u.limite FROM ultima u
                         WHERE NOT EXISTS (SELECT 1 FROM frenos f WHERE f.desde >= u.corte AND f.porque <> 'SUSPENDIDA')
                        """,
                        expedienteId,
                        expedienteId,
                        tipo.name())
                .map(f -> new Pausa(f.get("corte", OffsetDateTime.class), f.get("limite", OffsetDateTime.class)));
    }

    /** El plazo de ese expediente esta frenado en este momento. */
    public Optional<Freno> frenado(DSLContext dsl, UUID expedienteId) {
        return ultimoFreno(dsl, expedienteId).filter(f -> f.hasta().isEmpty());
    }

    /**
     * Los expedientes de la persona a los que su ultimo freno les toco un plazo: los que tenian una constancia que dejo de
     * valer, y los que se abrieron o se rechazaron con el freno puesto. Ordenados: los candados se toman en un solo orden.
     */
    public List<UUID> alcanzados(DSLContext dsl, UUID usuarioId) {
        return dsl.fetch(
                        """
                        SELECT r.id FROM garantia.registro_incumplimiento r
                          JOIN LATERAL (SELECT max(f.desde) AS desde FROM garantia.fn_gar_frenos(r.id) f) u
                            ON u.desde IS NOT NULL
                         WHERE r.usuario_id = ?
                           AND (r.detectado_en >= u.desde
                             OR EXISTS (SELECT 1 FROM garantia.descargo_participante d
                                         WHERE d.registro_id = r.id AND d.resuelto_en >= u.desde)
                             OR garantia.fn_gar_rechazo_por_avisar(r.id)
                             OR EXISTS (SELECT 1 FROM garantia.constancia_aviso_expediente c
                                         WHERE c.registro_id = r.id
                                           AND NOT garantia.fn_gar_constancia_vale(r.id, c.guardado_en, c.limite)))
                         ORDER BY r.id
                        """,
                        usuarioId)
                .getValues(0, UUID.class);
    }
}
