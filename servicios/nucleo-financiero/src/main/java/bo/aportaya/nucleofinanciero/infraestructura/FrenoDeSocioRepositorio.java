package bo.aportaya.nucleofinanciero.infraestructura;

import bo.aportaya.nucleofinanciero.socios.dominio.FrenoDeSocios.Freno;
import bo.aportaya.plataforma.datos.Datos;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo ultimo que se sabe del freno de un negocio, en su billetera ({@code freno_version}, {@code frenada_en}). Va en esa fila porque
 * es la que bloquea todo lo que saca plata: el aviso y el retiro se turnan en ella.
 */
@Component
public class FrenoDeSocioRepositorio {

    /** Anota solo si es mas nuevo que lo sabido: un aviso repetido o que llega tarde no cambia nada. */
    public boolean anotar(DSLContext dsl, UUID socioId, Freno freno, OffsetDateTime ahora) {
        return Datos.comoSistema(
                dsl,
                () -> dsl.execute(
                                """
                                UPDATE nucleo_financiero.cuenta_billetera
                                   SET freno_version = ?,
                                       frenada_en = CASE WHEN ? THEN COALESCE(frenada_en, ?::timestamptz) END
                                 WHERE socio_comercial_id = ? AND tipo = 'SOCIO_COMERCIAL'
                                   AND (freno_version IS NULL OR freno_version < ?)
                                """,
                                freno.version(),
                                freno.frenado(),
                                ahora,
                                socioId,
                                freno.version())
                        > 0);
    }

    /** Vacio si de ese negocio todavia no se sabe nada. */
    public Optional<Freno> deLaCuenta(DSLContext dsl, UUID cuentaId) {
        return Datos.comoSistema(dsl, () -> Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT freno_version, frenada_en IS NOT NULL AS frenada
                          FROM nucleo_financiero.cuenta_billetera
                         WHERE id = ? AND freno_version IS NOT NULL
                        """,
                        cuentaId))
                .map(f -> new Freno(f.get("frenada", Boolean.class), f.get("freno_version", Long.class))));
    }

    /** El negocio dueño de la billetera de esa orden, con la fila bloqueada; vacio si es de una persona. */
    public Optional<Duenio> bloquearDeLaOrden(DSLContext dsl, UUID ordenId) {
        return Datos.comoSistema(dsl, () -> Optional.ofNullable(dsl.fetchOne(
                        """
                        SELECT c.id, c.socio_comercial_id
                          FROM nucleo_financiero.cuenta_billetera c
                          JOIN nucleo_financiero.orden_retiro o ON o.cuenta_billetera_id = c.id
                         WHERE o.id = ? AND c.tipo = 'SOCIO_COMERCIAL'
                           FOR UPDATE OF c
                        """,
                        ordenId))
                .map(f -> new Duenio(f.get("id", UUID.class), f.get("socio_comercial_id", UUID.class))));
    }

    public record Duenio(UUID cuentaId, UUID socioId) {}
}
