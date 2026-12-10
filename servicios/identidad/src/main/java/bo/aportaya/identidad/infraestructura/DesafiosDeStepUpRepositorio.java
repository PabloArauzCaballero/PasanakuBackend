package bo.aportaya.identidad.infraestructura;

import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

/**
 * F1.L4.M16 · los desafios de step-up abiertos, en {@code identidad.desafio_step_up}: el estado que vivia en un mapa del
 * proceso y que con varias replicas hacia que un desafio abierto en una no existiera en la otra.
 *
 * <p>Se leen y se escriben con el contexto de la PERSONA (la politica de fila deja a cada quien ver los suyos): el desafio es
 * de quien lo abre y de nadie mas. Un solo uso, acierte o no: {@link #consumir} es un UPDATE condicional, asi que de dos
 * presentaciones simultaneas gana una (la precondicion va en la escritura, regla 96.3.2). La fila nunca guarda un codigo ni
 * una evidencia.
 */
@Repository
public class DesafiosDeStepUpRepositorio {

    /** Lo que se recupera al consumir un desafio: lo que la evidencia va a confirmar. */
    public record Abierto(
            UUID id,
            UUID usuarioId,
            String proposito,
            String tipoDeFactor,
            Instant expiraEn,
            AtaduraDeEvidencia atadura,
            String huellaDeLigadura) {}

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }

    public void abrir(
            DSLContext dsl,
            UUID id,
            UUID usuarioId,
            String proposito,
            String tipoDeFactor,
            Instant ahora,
            Instant expiraEn,
            AtaduraDeEvidencia atadura,
            String huellaDeLigadura) {
        dsl.execute(
                """
                INSERT INTO identidad.desafio_step_up (id, usuario_id, proposito, tipo_factor, emitido_en, expira_en,
                                                       audiencia, acto, recurso_id, monto, moneda, ligadura)
                VALUES (?, ?, ?, ?, ?::timestamptz, ?::timestamptz, ?, ?, ?, ?, ?, ?)
                """,
                id,
                usuarioId,
                proposito,
                tipoDeFactor,
                utc(ahora),
                utc(expiraEn),
                atadura == null ? null : atadura.audiencia(),
                atadura == null ? null : atadura.acto(),
                atadura == null ? null : atadura.recurso(),
                atadura == null ? null : atadura.monto(),
                atadura == null || atadura.moneda() == null
                        ? null
                        : atadura.moneda().name(),
                huellaDeLigadura);
    }

    /**
     * Consume el desafio si es de {@code usuarioId}, sigue vigente y no se uso: lo marca usado y lo devuelve. Vacio si no
     * existe, es de otro, ya se uso o vencio (el que lo conozca por id no lo quema si no es suyo).
     */
    public Optional<Abierto> consumir(DSLContext dsl, UUID id, UUID usuarioId, Instant ahora) {
        var fila = dsl.fetchOne(
                """
                UPDATE identidad.desafio_step_up SET consumido_en = ?::timestamptz
                WHERE id = ? AND usuario_id = ? AND consumido_en IS NULL AND expira_en > ?::timestamptz
                RETURNING proposito, tipo_factor, expira_en, audiencia, acto, recurso_id, monto, moneda, ligadura
                """,
                utc(ahora),
                id,
                usuarioId,
                utc(ahora));
        if (fila == null) {
            return Optional.empty();
        }
        String acto = fila.get("acto", String.class);
        BigDecimal monto = fila.get("monto", BigDecimal.class);
        String moneda = fila.get("moneda", String.class);
        AtaduraDeEvidencia atadura = acto == null
                ? null
                : new AtaduraDeEvidencia(
                        fila.get("audiencia", String.class),
                        acto,
                        fila.get("recurso_id", UUID.class),
                        monto == null ? null : monto.setScale(2),
                        moneda == null ? null : Moneda.valueOf(moneda.trim()));
        return Optional.of(new Abierto(
                id,
                usuarioId,
                fila.get("proposito", String.class),
                fila.get("tipo_factor", String.class),
                fila.get("expira_en", OffsetDateTime.class).toInstant(),
                atadura,
                // La ligadura se guarda como huella: lo que se firma es esa huella, no los campos.
                fila.get("ligadura", String.class)));
    }
}
