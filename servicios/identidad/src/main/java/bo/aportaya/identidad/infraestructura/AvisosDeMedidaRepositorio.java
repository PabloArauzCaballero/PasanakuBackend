package bo.aportaya.identidad.infraestructura;

import static bo.aportaya.identidad.generado.Tables.EXPEDIENTE_MEDIDA_CUENTA;
import static bo.aportaya.identidad.generado.Tables.HECHO_DEL_AVISO_DE_MEDIDA;

import bo.aportaya.identidad.dominio.AvisoDeMedida;
import bo.aportaya.identidad.dominio.AvisoDeMedida.Hecho;
import bo.aportaya.identidad.dominio.AvisoDeMedida.SinAviso;
import bo.aportaya.identidad.dominio.AvisoDeMedida.Via;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-134 · que paso con cada aviso de una medida y cual hizo correr el plazo. Los hechos no se editan. */
public final class AvisosDeMedidaRepositorio {

    /** {@code false} si ese hecho de ese mensaje ya estaba: el reintento no cambia nada. */
    public boolean anotar(DSLContext dsl, UUID expedienteId, AvisoDeMedida a, OffsetDateTime ahora) {
        return dsl.insertInto(HECHO_DEL_AVISO_DE_MEDIDA)
                        .set(HECHO_DEL_AVISO_DE_MEDIDA.EXPEDIENTE_MEDIDA_CUENTA_ID, expedienteId)
                        .set(HECHO_DEL_AVISO_DE_MEDIDA.MENSAJE_ID, a.mensajeId())
                        .set(HECHO_DEL_AVISO_DE_MEDIDA.HECHO, a.hecho().name())
                        .set(HECHO_DEL_AVISO_DE_MEDIDA.FUENTE, a.fuente().orElse(null))
                        .set(HECHO_DEL_AVISO_DE_MEDIDA.OCURRIDO_EN, a.ocurridoEn())
                        .set(HECHO_DEL_AVISO_DE_MEDIDA.REGISTRADO_EN, ahora)
                        .onConflictDoNothing()
                        .execute()
                == 1;
    }

    public Optional<Via> valio(DSLContext dsl, UUID expedienteId) {
        return dsl.select(EXPEDIENTE_MEDIDA_CUENTA.AVISADA_POR)
                .from(EXPEDIENTE_MEDIDA_CUENTA)
                .where(EXPEDIENTE_MEDIDA_CUENTA.ID.eq(expedienteId))
                .fetchOptional(EXPEDIENTE_MEDIDA_CUENTA.AVISADA_POR)
                .map(Via::valueOf);
    }

    /** Si el correo de ese mensaje fue aceptado a tiempo para el texto que hoy se le muestra. */
    public boolean correoAceptadoDesde(DSLContext dsl, UUID expedienteId, UUID mensajeId, OffsetDateTime desde) {
        return dsl.fetchExists(
                HECHO_DEL_AVISO_DE_MEDIDA,
                HECHO_DEL_AVISO_DE_MEDIDA
                        .EXPEDIENTE_MEDIDA_CUENTA_ID
                        .eq(expedienteId)
                        .and(HECHO_DEL_AVISO_DE_MEDIDA.MENSAJE_ID.eq(mensajeId))
                        .and(HECHO_DEL_AVISO_DE_MEDIDA.HECHO.eq("CORREO_ACEPTADO"))
                        .and(HECHO_DEL_AVISO_DE_MEDIDA.OCURRIDO_EN.ge(desde)));
    }

    /** Un hecho que sigue valiendo: visto en la bandeja, o correo aceptado que no volvio. */
    public record Valido(Hecho hecho, OffsetDateTime ocurridoEn) {}

    /** Lo anotado que vale para el texto que hoy se le muestra, sin los correos que volvieron, en el orden que sea que llegaron. */
    public List<Valido> validosDesde(DSLContext dsl, UUID expedienteId, OffsetDateTime desde) {
        var rechazado = HECHO_DEL_AVISO_DE_MEDIDA.as("rechazado");
        return dsl.select(HECHO_DEL_AVISO_DE_MEDIDA.HECHO, HECHO_DEL_AVISO_DE_MEDIDA.OCURRIDO_EN)
                .from(HECHO_DEL_AVISO_DE_MEDIDA)
                .where(HECHO_DEL_AVISO_DE_MEDIDA.EXPEDIENTE_MEDIDA_CUENTA_ID.eq(expedienteId))
                .and(HECHO_DEL_AVISO_DE_MEDIDA.OCURRIDO_EN.ge(desde))
                .and(HECHO_DEL_AVISO_DE_MEDIDA
                        .HECHO
                        .eq(Hecho.VISTO_EN_BANDEJA.name())
                        .or(HECHO_DEL_AVISO_DE_MEDIDA
                                .HECHO
                                .eq(Hecho.CORREO_ACEPTADO.name())
                                .andNotExists(dsl.selectOne()
                                        .from(rechazado)
                                        .where(rechazado.EXPEDIENTE_MEDIDA_CUENTA_ID.eq(expedienteId))
                                        .and(rechazado.MENSAJE_ID.eq(HECHO_DEL_AVISO_DE_MEDIDA.MENSAJE_ID))
                                        .and(rechazado.HECHO.eq(Hecho.CORREO_RECHAZADO.name())))))
                .fetch(f -> new Valido(Hecho.valueOf(f.value1()), f.value2()));
    }

    /** Vale el primero de los dos: un aviso posterior al que ya valio no mueve el plazo. */
    public boolean avisada(DSLContext dsl, UUID id, OffsetDateTime desde, OffsetDateTime limite, Via via) {
        return dsl.update(EXPEDIENTE_MEDIDA_CUENTA)
                        .set(EXPEDIENTE_MEDIDA_CUENTA.NOTIFICADA_EN, desde)
                        .set(EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO, limite)
                        .set(EXPEDIENTE_MEDIDA_CUENTA.AVISADA_POR, via.name())
                        .where(EXPEDIENTE_MEDIDA_CUENTA.ID.eq(id))
                        .and(EXPEDIENTE_MEDIDA_CUENTA.DECIDIDA_EN.isNull())
                        .and(EXPEDIENTE_MEDIDA_CUENTA
                                .FECHA_LIMITE_DESCARGO
                                .isNull()
                                .or(EXPEDIENTE_MEDIDA_CUENTA.NOTIFICADA_EN.gt(desde)))
                        .execute()
                == 1;
    }

    /** El correo volvio: el plazo se detiene y el caso queda sin aviso. */
    public boolean dejaDeEstarAvisada(DSLContext dsl, UUID id) {
        return dsl.update(EXPEDIENTE_MEDIDA_CUENTA)
                        .setNull(EXPEDIENTE_MEDIDA_CUENTA.NOTIFICADA_EN)
                        .setNull(EXPEDIENTE_MEDIDA_CUENTA.FECHA_LIMITE_DESCARGO)
                        .setNull(EXPEDIENTE_MEDIDA_CUENTA.AVISADA_POR)
                        .where(EXPEDIENTE_MEDIDA_CUENTA.ID.eq(id))
                        .and(EXPEDIENTE_MEDIDA_CUENTA.DECIDIDA_EN.isNull())
                        .and(EXPEDIENTE_MEDIDA_CUENTA.AVISADA_POR.eq(Via.CORREO.name()))
                        .execute()
                == 1;
    }

    /** Los casos abiertos que nadie puede dar por avisados, del que mas espera al que menos. */
    public List<SinAviso> sinAviso(DSLContext dsl, UUID despuesDe, int limite) {
        return dsl.fetch(
                        """
                        WITH caso AS (
                          SELECT e.id, e.cautelar, e.decidida_en IS NOT NULL AS decidida,
                                 t.listo_en, coalesce(t.listo_en, e.propuesta_en) AS espera_desde,
                                 (SELECT h.hecho FROM identidad.hecho_del_aviso_de_medida h
                                   WHERE h.expediente_medida_cuenta_id = e.id
                                     AND h.ocurrido_en >= coalesce(t.listo_en, e.propuesta_en)
                                   ORDER BY h.ocurrido_en DESC, h.id LIMIT 1) AS ultimo
                            FROM identidad.expediente_medida_cuenta e
                            LEFT JOIN LATERAL (
                                 SELECT max(x.revisado_en) AS listo_en FROM identidad.texto_de_medida_cuenta x
                                  WHERE x.expediente_medida_cuenta_id = e.id AND x.tipo = 'HECHOS'
                                    AND x.revision = 'APROBADO') t ON TRUE
                           WHERE e.cerrada_en IS NULL
                             AND ((e.decidida_en IS NULL AND e.fecha_limite_descargo IS NULL)
                               OR (e.avisada_por = 'CORREO' AND EXISTS (
                                     SELECT 1 FROM identidad.hecho_del_aviso_de_medida h
                                      WHERE h.expediente_medida_cuenta_id = e.id AND h.hecho = 'CORREO_RECHAZADO'
                                        AND h.ocurrido_en >= coalesce(t.listo_en, e.propuesta_en)))))
                        SELECT c.*, greatest(0, floor(extract(epoch FROM now() - c.espera_desde) / 86400))::int AS dias FROM caso c
                         WHERE ?::uuid IS NULL
                            OR (c.espera_desde, c.id) > (SELECT p.espera_desde, p.id FROM caso p WHERE p.id = ?::uuid)
                         ORDER BY c.espera_desde, c.id LIMIT ?
                        """,
                        despuesDe,
                        despuesDe,
                        limite)
                .map(r -> new SinAviso(
                        r.get("id", UUID.class),
                        r.get("cautelar", Boolean.class),
                        r.get("espera_desde", OffsetDateTime.class),
                        r.get("dias", Integer.class),
                        AvisoDeMedida.situacion(
                                r.get("decidida", Boolean.class),
                                r.get("listo_en") != null,
                                Optional.ofNullable(r.get("ultimo", String.class)))));
    }
}
