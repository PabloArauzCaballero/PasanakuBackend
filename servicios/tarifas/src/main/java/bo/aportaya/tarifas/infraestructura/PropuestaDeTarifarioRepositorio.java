package bo.aportaya.tarifas.infraestructura;

import bo.aportaya.tarifas.dominio.Propuesta;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

/** CU-34 · lo que se propuso y que se hizo con eso (R-TAR-31). */
@Repository
public class PropuestaDeTarifarioRepositorio {

    private static final String LEER =
            """
            SELECT p.*, t.codigo FROM tarifas.propuesta_tarifario p
            JOIN catalogo.tarifario t ON t.id = p.tarifario_base_id
            """;

    public UUID insertar(DSLContext dsl, Propuesta p, UUID clave) {
        dsl.execute(
                """
                INSERT INTO tarifas.propuesta_tarifario (id, tarifario_base_id, nombre, tipo_cambio, dias_preaviso,
                    acta_comite, url_publicacion, hash_documento, canal_aviso, permite_rescision_sin_costo,
                    delta_ingreso_estimado, moneda, usuarios_impactados, estado, propuesta_por, propuesta_en,
                    clave_idempotencia) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,'PROPUESTA',?,?::timestamptz,?)
                """,
                p.id(),
                p.tarifarioBaseId(),
                p.nombre(),
                p.tipoCambio(),
                (short) p.diasPreaviso(),
                p.actaComite(),
                p.urlPublicacion(),
                p.hashDocumento(),
                p.canalAviso(),
                p.permiteRescisionSinCosto(),
                p.deltaIngresoEstimado(),
                p.moneda(),
                p.usuariosImpactados(),
                p.propuestaPor(),
                p.propuestaEn(),
                clave);
        return p.id();
    }

    public Optional<Propuesta> porClave(DSLContext dsl, UUID clave) {
        return dsl.fetchOptional(LEER + " WHERE p.clave_idempotencia = ?", clave)
                .map(this::leer);
    }

    public Optional<Propuesta> ver(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(LEER + " WHERE p.id = ?", id).map(this::leer);
    }

    /** Como {@link #ver}, con la fila tomada hasta el fin de la transaccion: dos decisiones a la vez se ordenan aca. */
    public Optional<Propuesta> tomar(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(LEER + " WHERE p.id = ? FOR UPDATE OF p", id).map(this::leer);
    }

    /** Cierra la propuesta solo si sigue pendiente y quien decide no es quien propuso. */
    public boolean resolver(
            DSLContext dsl,
            UUID id,
            String estado,
            UUID quien,
            OffsetDateTime cuando,
            String motivo,
            UUID tarifarioId) {
        return dsl.execute(
                        """
                        UPDATE tarifas.propuesta_tarifario
                        SET estado = ?, resuelta_por = ?, resuelta_en = ?::timestamptz,
                            motivo_devolucion = ?, tarifario_id = ?
                        WHERE id = ? AND estado = 'PROPUESTA' AND propuesta_por <> ?
                        """,
                        estado,
                        quien,
                        cuando,
                        motivo,
                        tarifarioId,
                        id,
                        quien)
                == 1;
    }

    public List<Propuesta> listar(DSLContext dsl, String estado, OffsetDateTime antesDe, UUID antesDeId, int limite) {
        Condition condicion = DSL.noCondition();
        if (estado != null) {
            condicion = condicion.and("p.estado = ?", estado);
        }
        if (antesDe != null) {
            condicion = condicion.and("(p.propuesta_en, p.id) < (?::timestamptz, ?::uuid)", antesDe, antesDeId);
        }
        return dsl.fetch(
                        "{0} WHERE {1} ORDER BY p.propuesta_en DESC, p.id DESC LIMIT {2}",
                        DSL.sql(LEER), condicion, DSL.inline(limite))
                .map(this::leer);
    }

    private Propuesta leer(Record f) {
        return new Propuesta(
                f.get("id", UUID.class),
                f.get("tarifario_base_id", UUID.class),
                f.get("codigo", String.class),
                f.get("nombre", String.class),
                f.get("tipo_cambio", String.class),
                f.get("dias_preaviso", Integer.class),
                f.get("acta_comite", String.class),
                f.get("url_publicacion", String.class),
                f.get("hash_documento", String.class),
                f.get("canal_aviso", String.class),
                f.get("permite_rescision_sin_costo", Boolean.class),
                f.get("delta_ingreso_estimado", BigDecimal.class),
                f.get("moneda", String.class),
                f.get("usuarios_impactados", Integer.class),
                f.get("estado", String.class),
                f.get("propuesta_por", UUID.class),
                f.get("propuesta_en", OffsetDateTime.class),
                f.get("resuelta_por", UUID.class),
                f.get("resuelta_en", OffsetDateTime.class),
                f.get("motivo_devolucion", String.class),
                f.get("tarifario_id", UUID.class));
    }
}
