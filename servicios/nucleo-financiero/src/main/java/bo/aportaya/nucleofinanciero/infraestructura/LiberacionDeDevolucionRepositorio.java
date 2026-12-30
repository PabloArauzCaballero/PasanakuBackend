package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/** {@code liberacion_de_devolucion} (R-BIL-65): el permiso de una sola vez para devolver desde un negocio frenado. */
@Component
public class LiberacionDeDevolucionRepositorio {

    public record Permiso(UUID id, UUID solicitudId, UUID socioId, UUID pedidaPor, UUID aprobadaPor, boolean usada) {}

    public Optional<Permiso> deLaSolicitud(DSLContext dsl, UUID solicitudId) {
        return Datos.comoSistema(dsl, () -> Optional.ofNullable(dsl.fetchOne(
                        """
                                SELECT id, solicitud_reverso_id, socio_comercial_id, pedida_por, aprobada_por,
                                       usada_en IS NOT NULL AS usada
                                  FROM nucleo_financiero.liberacion_de_devolucion
                                 WHERE solicitud_reverso_id = ? FOR UPDATE
                                """,
                        solicitudId))
                .map(LiberacionDeDevolucionRepositorio::leer));
    }

    /** Falso si esa solicitud ya tenia un permiso: la unicidad la pone el indice, no un SELECT previo. */
    public boolean pedir(
            DSLContext dsl, UUID solicitudId, UUID socioId, String motivo, UUID persona, OffsetDateTime ahora) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                                """
                                INSERT INTO nucleo_financiero.liberacion_de_devolucion
                                    (solicitud_reverso_id, socio_comercial_id, motivo, pedida_por, pedida_en)
                                VALUES (?, ?, ?, ?, ?::timestamptz)
                                ON CONFLICT (solicitud_reverso_id) DO NOTHING
                                """,
                                solicitudId,
                                socioId,
                                motivo,
                                persona,
                                ahora)
                        > 0);
    }

    public boolean aprobar(DSLContext dsl, UUID id, UUID persona, OffsetDateTime ahora) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                                """
                                UPDATE nucleo_financiero.liberacion_de_devolucion
                                   SET aprobada_por = ?, aprobada_en = ?::timestamptz
                                 WHERE id = ? AND aprobada_por IS NULL AND pedida_por <> ?
                                """,
                                persona,
                                ahora,
                                id,
                                persona)
                        > 0);
    }

    /** Gasta el permiso aprobado de esa solicitud para ese negocio; falso si no hay uno sin usar. */
    public boolean consumir(DSLContext dsl, UUID solicitudId, UUID socioId, OffsetDateTime ahora) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                                """
                                UPDATE nucleo_financiero.liberacion_de_devolucion SET usada_en = ?::timestamptz
                                 WHERE solicitud_reverso_id = ? AND socio_comercial_id = ?
                                   AND aprobada_por IS NOT NULL AND usada_en IS NULL
                                """,
                                ahora,
                                solicitudId,
                                socioId)
                        > 0);
    }

    /** PERSONA, GRUPO, SOCIO_COMERCIAL...: el tipo de la billetera a la que vuelve la plata. */
    public String tipoDe(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(
                dsl, () -> dsl.fetchOne("SELECT tipo FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuentaId)
                        .get("tipo", String.class));
    }

    /** El negocio dueño de esa billetera, frenado o no; vacio si es de una persona o de un grupo. */
    public Optional<UUID> negocioDe(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(dsl, () -> Optional.ofNullable(dsl.fetchOne(
                        """
                                SELECT socio_comercial_id FROM nucleo_financiero.cuenta_billetera
                                 WHERE id = ? AND tipo = 'SOCIO_COMERCIAL'
                                """,
                        cuentaId))
                .map(f -> f.get("socio_comercial_id", UUID.class)));
    }

    public boolean estaFrenado(DSLContext dsl, UUID socioId) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.fetchOne(
                                """
                                SELECT 1 FROM nucleo_financiero.cuenta_billetera
                                 WHERE socio_comercial_id = ? AND tipo = 'SOCIO_COMERCIAL' AND frenada_en IS NOT NULL
                                 LIMIT 1
                                """,
                                socioId)
                        != null);
    }

    /** El negocio frenado dueño de esa billetera; vacio si es de una persona, de un grupo o de un negocio libre. */
    public Optional<UUID> negocioFrenado(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(dsl, () -> Optional.ofNullable(dsl.fetchOne(
                        """
                                SELECT socio_comercial_id FROM nucleo_financiero.cuenta_billetera
                                 WHERE id = ? AND tipo = 'SOCIO_COMERCIAL' AND frenada_en IS NOT NULL
                                """,
                        cuentaId))
                .map(f -> f.get("socio_comercial_id", UUID.class)));
    }

    private static Permiso leer(Record f) {
        return new Permiso(
                f.get("id", UUID.class),
                f.get("solicitud_reverso_id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("pedida_por", UUID.class),
                f.get("aprobada_por", UUID.class),
                f.get("usada", Boolean.class));
    }
}
