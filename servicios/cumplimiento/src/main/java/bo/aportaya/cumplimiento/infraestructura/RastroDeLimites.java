package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.cribados.infraestructura.BitacoraDeCribados;
import bo.aportaya.cumplimiento.dominio.EvaluacionDeLimites;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.math.BigDecimal;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Con que se decidio cada evaluacion de limites (CU-40), en {@code comun.bitacora_evento}: append-only, encadenada y
 * reservada. No viaja por la mensajeria porque lleva un importe atribuible a una persona (regla 90.2.1).
 */
@Component
public class RastroDeLimites {

    public static final String ENTIDAD = "evaluacion_de_limites";

    public void evaluacion(
            DSLContext dsl,
            UUID cuentaId,
            String concepto,
            BigDecimal monto,
            String nivel,
            EvaluacionDeLimites.Veredicto veredicto,
            ContextoSesion ctx) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_rol, origen, correlation_id, valor_nuevo, motivo, fecha_hora)
                VALUES (gen_random_uuid(), ?, ?, ?, ?, 'API_PUBLICA', ?,
                        jsonb_build_object('concepto', ?::text, 'monto', ?::text, 'nivelDiligencia', ?::text,
                                           'motivoRechazo', ?::text),
                        'CU-40: evaluacion de limites', now())
                """,
                ENTIDAD,
                cuentaId,
                veredicto.permitido() ? "APROBACION" : "RECHAZO",
                ctx.rol(),
                BitacoraDeCribados.correlacion(ctx),
                concepto,
                monto.toPlainString(),
                nivel,
                veredicto.motivoRechazo());
    }
}
