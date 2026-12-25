package bo.aportaya.publicidad.socios.infraestructura;

import bo.aportaya.publicidad.socios.dominio.NombreDePersona.Parecido;
import bo.aportaya.publicidad.socios.dominio.PosibleVinculo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/** Los casos de personas del equipo que podrian ser duenas de un negocio (R-PUB-35, CU-143). */
@Component
public class PosiblesVinculosRepositorio {

    private static final String CASOS =
            """
            SELECT v.id, v.socio_comercial_id, s.razon_social, v.persona_id, b.nombre, b.documento, v.parecido, v.estado,
                   v.resuelto_por, v.abierto_en,
                   (EXISTS (SELECT 1 FROM publicidad.expediente_kyb_socio e
                             WHERE e.socio_comercial_id = v.socio_comercial_id AND e.resuelto_por = v.persona_id)
                    OR EXISTS (SELECT 1 FROM publicidad.cribado_de_socio c
                                WHERE c.socio_comercial_id = v.socio_comercial_id
                                  AND v.persona_id IN (c.resuelto_por, c.liberado_por))) AS ya_decidio
              FROM publicidad.posible_vinculo_negocio v
              JOIN publicidad.beneficiario_final_socio b ON b.id = v.beneficiario_final_socio_id
              JOIN publicidad.socio_comercial s ON s.id = v.socio_comercial_id
            """;

    /** Los abiertos, y los de quien mira aunque esten resueltos: es como se entera. */
    public List<PosibleVinculo> pagina(
            DSLContext dsl, UUID quienMira, OffsetDateTime despuesDe, UUID despuesDeId, int limite) {
        return dsl.fetch(
                        CASOS
                                + """
                                WHERE (v.estado = 'ABIERTO' OR v.persona_id = ?::uuid)
                                  AND (?::timestamptz IS NULL OR (v.abierto_en, v.id) > (?::timestamptz, ?::uuid))
                                ORDER BY v.abierto_en, v.id
                                LIMIT ?
                                """,
                        quienMira,
                        despuesDe,
                        despuesDe,
                        despuesDeId,
                        limite)
                .map(PosiblesVinculosRepositorio::caso);
    }

    public Optional<PosibleVinculo> uno(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(CASOS + " WHERE v.id = ?::uuid", id).map(PosiblesVinculosRepositorio::caso);
    }

    /** 1 si lo resolvio esta llamada; 0 si otra llego antes. */
    public int resolver(DSLContext dsl, UUID id, String decision, UUID quien, String motivo, OffsetDateTime ahora) {
        return dsl.execute(
                """
                UPDATE publicidad.posible_vinculo_negocio
                   SET estado = ?, resuelto_por = ?::uuid, motivo = ?, resuelto_en = ?::timestamptz
                 WHERE id = ?::uuid AND estado = 'ABIERTO'
                """,
                decision,
                quien,
                motivo,
                ahora,
                id);
    }

    /** Quien tiene un caso propio en ese negocio que nadie descarto. */
    public boolean tieneCasoPropio(DSLContext dsl, UUID socioId, UUID personaId) {
        return dsl.fetchOptional(
                        """
                        SELECT 1 FROM publicidad.posible_vinculo_negocio
                         WHERE socio_comercial_id = ?::uuid AND persona_id = ?::uuid AND estado <> 'OTRA_PERSONA' LIMIT 1
                        """,
                        socioId,
                        personaId)
                .isPresent();
    }

    private static PosibleVinculo caso(org.jooq.Record f) {
        return new PosibleVinculo(
                f.get("id", UUID.class),
                f.get("socio_comercial_id", UUID.class),
                f.get("razon_social", String.class),
                f.get("persona_id", UUID.class),
                f.get("nombre", String.class),
                f.get("documento", String.class),
                Parecido.valueOf(f.get("parecido", String.class)),
                PosibleVinculo.Estado.valueOf(f.get("estado", String.class)),
                f.get("resuelto_por", UUID.class),
                f.get("ya_decidio", Boolean.class),
                f.get("abierto_en", OffsetDateTime.class));
    }
}
