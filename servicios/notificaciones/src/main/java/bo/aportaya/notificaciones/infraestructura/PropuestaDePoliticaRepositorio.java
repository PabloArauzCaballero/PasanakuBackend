package bo.aportaya.notificaciones.infraestructura;

import bo.aportaya.notificaciones.dominio.campanas.PoliticaDeMarketing;
import bo.aportaya.notificaciones.dominio.campanas.PropuestaDePolitica;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;

/**
 * {@code propuesta_politica_marketing}. Quien propone no aprueba: va en la escritura y ademas lo exige la base (R-NOT-10),
 * que tampoco deja regir una politica que no salga de una propuesta aprobada con esos mismos valores.
 */
@Component
public class PropuestaDePoliticaRepositorio {

    private static final String COLUMNAS =
            """
            SELECT id, descanso_desde, descanso_hasta, maximo_envios, ventana_dias, estado, propuesta_por, propuesta_en
              FROM notificaciones.propuesta_politica_marketing
            """;

    /** {@code false} si ya hay otra pendiente, o si esa clave ya propuso. */
    public boolean proponer(DSLContext dsl, PoliticaDeMarketing p, UUID quien, UUID clave, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        INSERT INTO notificaciones.propuesta_politica_marketing
                            (id, descanso_desde, descanso_hasta, maximo_envios, ventana_dias, estado, propuesta_por,
                             propuesta_en, clave_idempotencia)
                        VALUES (gen_random_uuid(), ?::time, ?::time, ?, ?, 'PENDIENTE', ?, ?::timestamptz, ?)
                        ON CONFLICT DO NOTHING
                        """,
                        p.descansoDesde(),
                        p.descansoHasta(),
                        (short) p.maximoEnvios(),
                        (short) p.ventanaDias(),
                        quien,
                        ahora,
                        clave)
                == 1;
    }

    public Optional<PropuestaDePolitica> porClave(DSLContext dsl, UUID clave) {
        return dsl.resultQuery(COLUMNAS + " WHERE clave_idempotencia = ?", clave)
                .fetchOptional(PropuestaDePoliticaRepositorio::leer);
    }

    public Optional<PropuestaDePolitica> porId(DSLContext dsl, UUID id) {
        return dsl.resultQuery(COLUMNAS + " WHERE id = ?", id).fetchOptional(PropuestaDePoliticaRepositorio::leer);
    }

    public Optional<PropuestaDePolitica> pendiente(DSLContext dsl) {
        return dsl.resultQuery(COLUMNAS + " WHERE estado = 'PENDIENTE'")
                .fetchOptional(PropuestaDePoliticaRepositorio::leer);
    }

    public boolean aprobar(DSLContext dsl, UUID id, UUID revisor, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE notificaciones.propuesta_politica_marketing
                           SET estado = 'APROBADA', revisada_por = ?, revisada_en = ?::timestamptz
                         WHERE id = ? AND estado = 'PENDIENTE' AND propuesta_por <> ?
                        """,
                        revisor,
                        ahora,
                        id,
                        revisor)
                == 1;
    }

    /** Descartarla deja todo como estaba: puede hacerlo cualquiera de las dos personas. */
    public boolean rechazar(DSLContext dsl, UUID id, UUID quien, OffsetDateTime ahora) {
        return dsl.execute(
                        """
                        UPDATE notificaciones.propuesta_politica_marketing
                           SET estado = 'RECHAZADA', revisada_por = ?, revisada_en = ?::timestamptz
                         WHERE id = ? AND estado = 'PENDIENTE'
                        """,
                        quien,
                        ahora,
                        id)
                == 1;
    }

    /** Lo aprobado empieza a regir: una fila nueva (append-only), copiada de la propuesta. */
    public void regir(DSLContext dsl, UUID propuestaId, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO notificaciones.politica_marketing
                    (id, descanso_desde, descanso_hasta, maximo_envios, ventana_dias, provisoria, definida_por,
                     aprobada_por, propuesta_id, vigente_desde)
                SELECT gen_random_uuid(), p.descanso_desde, p.descanso_hasta, p.maximo_envios, p.ventana_dias, false,
                       p.propuesta_por, p.revisada_por, p.id, ?::timestamptz
                  FROM notificaciones.propuesta_politica_marketing p WHERE p.id = ? AND p.estado = 'APROBADA'
                """,
                ahora,
                propuestaId);
    }

    private static PropuestaDePolitica leer(Record f) {
        return new PropuestaDePolitica(
                f.get("id", UUID.class),
                new PoliticaDeMarketing(
                        f.get("descanso_desde", LocalTime.class),
                        f.get("descanso_hasta", LocalTime.class),
                        f.get("maximo_envios", Integer.class),
                        f.get("ventana_dias", Integer.class),
                        false),
                f.get("estado", String.class),
                f.get("propuesta_por", UUID.class),
                f.get("propuesta_en", OffsetDateTime.class));
    }
}
