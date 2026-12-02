package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.ClasificacionPep.BeneficiarioFinal;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Component;

/** Escribe {@code declaracion_pep} y {@code beneficiario_final}. */
@Component
public class DeclaracionPepRepositorio {

    public UUID declarar(
            DSLContext dsl,
            UUID usuarioId,
            boolean esPep,
            Optional<String> tipoPep,
            Optional<String> cargo,
            Optional<String> institucion,
            OffsetDateTime momento) {

        UUID id = UUID.randomUUID();
        dsl.insertInto(DSL.table(DSL.name("cumplimiento", "declaracion_pep")))
                .set(DSL.field("id", UUID.class), id)
                .set(DSL.field("usuario_id", UUID.class), usuarioId)
                .set(DSL.field("es_pep", Boolean.class), esPep)
                .set(DSL.field("tipo_pep", String.class), tipoPep.orElse(null))
                .set(DSL.field("cargo", String.class), cargo.orElse(null))
                .set(DSL.field("institucion", String.class), institucion.orElse(null))
                .set(DSL.field("declarada_en", OffsetDateTime.class), momento)
                .execute();
        return id;
    }

    /**
     * Los beneficiarios finales del titular.
     *
     * <p>La estructura de control es una foto completa, no una lista incremental: re-declarar reemplaza la foto. Pero
     * la foto anterior NO se borra (B-27): es evidencia de debida diligencia y R-AUD-08 (Ley 393, 10 anios) prohibe
     * depurarla. Las filas vigentes se marcan {@code sustituido_en} y se insertan las nuevas; vigente es
     * {@code sustituido_en IS NULL} (indice {@code ix_beneficiario_final_vigentes}), y una fila sustituida no se puede
     * modificar (trigger {@code tg_beneficiario_sustituido_inmutable}). El rol del servicio no tiene ni necesita DELETE.
     */
    public void reemplazarBeneficiarios(DSLContext dsl, UUID usuarioId, List<BeneficiarioFinal> beneficiarios) {
        // Dos declaraciones simultaneas de la misma persona dejarian dos fotos vigentes (REV-6 R6-07): una a la vez.
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "beneficiario_final:" + usuarioId);
        // ck_beneficiario_final_sustitucion exige sustituido_en >= registrado_en. Ni el reloj de la aplicacion ni now()
        // (= INICIO de esta transaccion) sirven: si otra re-declaracion empezo despues, tomo el candado antes y dejo
        // sus
        // filas con un registrado_en posterior a nuestro now(), sustituirlas con now() viola el CHECK (500 y
        // declaracion
        // perdida, REV-6 R6-13). clock_timestamp() es la hora real DESPUES del candado, y GREATEST cubre un reloj de
        // base
        // que no avance.
        dsl.update(DSL.table(DSL.name("cumplimiento", "beneficiario_final")))
                .set(
                        DSL.field("sustituido_en", OffsetDateTime.class),
                        DSL.greatest(
                                DSL.field("clock_timestamp()", OffsetDateTime.class),
                                DSL.field("registrado_en", OffsetDateTime.class)))
                .where(DSL.field("usuario_id", UUID.class).eq(usuarioId))
                .and(DSL.field("sustituido_en").isNull())
                .execute();

        for (BeneficiarioFinal beneficiario : beneficiarios) {
            dsl.insertInto(DSL.table(DSL.name("cumplimiento", "beneficiario_final")))
                    .set(DSL.field("id", UUID.class), UUID.randomUUID())
                    .set(DSL.field("usuario_id", UUID.class), usuarioId)
                    .set(DSL.field("nombre", String.class), beneficiario.nombre())
                    .set(DSL.field("documento", String.class), beneficiario.documento())
                    // El porcentaje no se inventa: sin dato declarado va en cero, que
                    // es verificable, en vez de un numero verosimil que nadie dijo.
                    .set(DSL.field("porcentaje_participacion", BigDecimal.class), BigDecimal.ZERO)
                    .set(DSL.field("tipo_control", String.class), "PARTICIPACION_ACCIONARIA")
                    .execute();
        }
    }

    /** ¿Hay alguna declaracion PEP vigente para esa persona? Lo mismo que mira R-UIF-10. */
    public boolean esPepVigente(DSLContext dsl, UUID usuarioId) {
        return dsl.fetchCount(
                        DSL.table(DSL.name("cumplimiento", "declaracion_pep")),
                        DSL.field("usuario_id", UUID.class).eq(usuarioId),
                        DSL.field("es_pep", Boolean.class).isTrue(),
                        DSL.field("hasta")
                                .isNull()
                                .or(DSL.field("hasta", java.time.LocalDate.class)
                                        .ge(java.time.LocalDate.now())))
                > 0;
    }
}
