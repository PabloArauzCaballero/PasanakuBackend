package bo.aportaya.cumplimiento.infraestructura;

import bo.aportaya.cumplimiento.dominio.PlanDeContinuidad;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Lo que las acciones HTTP del backoffice (carril A · H9) necesitan leer ANTES de delegar en los casos de
 * uso: el estado guardado que decide si un pedido es un reintento de lo mismo o algo distinto, y los datos
 * que el servidor no le acepta al cliente (el plazo y el numero de un oficio ya registrado).
 */
@Component
public class AccionesDeCumplimientoRepositorio {

    public Optional<OficioGuardado> oficioPorNumero(DSLContext dsl, String numeroOficio) {
        return dsl.fetchOptional(
                        """
                SELECT id, autoridad, numero_oficio, plazo_respuesta, alcance, documento_url, estado, hash_documento,
                       registrado_por, preparada_por, preparada_en, respondido_por, respuesta_url
                  FROM cumplimiento.requerimiento_autoridad
                 WHERE numero_oficio = ?
                """,
                        numeroOficio)
                .map(f -> oficio(f));
    }

    public Optional<OficioGuardado> oficio(DSLContext dsl, UUID id) {
        return dsl.fetchOptional(
                        """
                SELECT id, autoridad, numero_oficio, plazo_respuesta, alcance, documento_url, estado, hash_documento,
                       registrado_por, preparada_por, preparada_en, respondido_por, respuesta_url
                  FROM cumplimiento.requerimiento_autoridad
                 WHERE id = ?
                """,
                        id)
                .map(f -> oficio(f));
    }

    public Optional<PruebaGuardada> prueba(
            DSLContext dsl, UUID planId, LocalDate fecha, String tipo, UUID ejecutadaPor) {
        return dsl.fetchOptional(
                        """
                SELECT id, rto_obtenido_minutos, rpo_obtenido_minutos, resultado
                  FROM cumplimiento.prueba_continuidad
                 WHERE plan_continuidad_id = ? AND fecha = ? AND tipo = ? AND ejecutada_por = ?
                 ORDER BY id
                 LIMIT 1
                """,
                        planId,
                        fecha,
                        tipo,
                        ejecutadaPor)
                .map(f -> new PruebaGuardada(
                        f.get("id", UUID.class),
                        f.get("rto_obtenido_minutos", Integer.class),
                        f.get("rpo_obtenido_minutos", Integer.class),
                        f.get("resultado", String.class)));
    }

    /** Los 100 que vencen antes. Hay uno por proceso critico: no se llega a ese numero. */
    public List<PlanDeContinuidad> planesDeContinuidad(DSLContext dsl) {
        return dsl.fetch(
                        """
                SELECT id, proceso_critico, rto_minutos, rpo_minutos, proxima_prueba
                  FROM cumplimiento.plan_continuidad ORDER BY proxima_prueba, id LIMIT 100
                """)
                .map(f -> new PlanDeContinuidad(
                        f.get("id", UUID.class),
                        f.get("proceso_critico", String.class),
                        f.get("rto_minutos", Integer.class),
                        f.get("rpo_minutos", Integer.class),
                        f.get("proxima_prueba", LocalDate.class)));
    }

    /** Regla 90.2.7: quien abrio la respuesta a una autoridad, sin su contenido. */
    public void anotarLectura(DSLContext dsl, UUID requerimientoId, ContextoSesion ctx) {
        dsl.execute(
                """
                INSERT INTO comun.bitacora_evento
                    (id, entidad, entidad_id, accion, actor_usuario_id, actor_rol, origen, correlation_id, motivo,
                     fecha_hora)
                VALUES (gen_random_uuid(), 'requerimiento_autoridad', ?, 'ACCESO_DATOS', ?, ?, 'PANEL_ADMIN', ?,
                        'consultarRespuestaDeRequerimiento', now())
                """,
                requerimientoId,
                ctx.usuarioId(),
                ctx.rol(),
                UUID.fromString(ctx.traza().id()));
    }

    private static OficioGuardado oficio(org.jooq.Record f) {
        return new OficioGuardado(
                f.get("id", UUID.class),
                f.get("autoridad", String.class),
                f.get("numero_oficio", String.class),
                f.get("plazo_respuesta", OffsetDateTime.class),
                f.get("alcance", String.class),
                f.get("documento_url", String.class),
                f.get("estado", String.class),
                f.get("hash_documento", String.class),
                f.get("registrado_por", UUID.class),
                f.get("preparada_por", UUID.class),
                f.get("preparada_en", OffsetDateTime.class),
                f.get("respondido_por", UUID.class),
                f.get("respuesta_url", String.class));
    }

    public record OficioGuardado(
            UUID id,
            String autoridad,
            String numeroOficio,
            OffsetDateTime plazoRespuesta,
            String alcance,
            String documentoUrl,
            String estado,
            String hashDocumento,
            UUID registradoPor,
            UUID preparadaPor,
            OffsetDateTime preparadaEn,
            UUID respondidoPor,
            String respuestaUrl) {

        /** Respondido o archivado: ya no se prepara ni se aprueba. */
        public boolean cerrado() {
            return "RESPONDIDO".equals(estado) || "ARCHIVADO".equals(estado);
        }
    }

    public record PruebaGuardada(UUID id, int rtoMinutos, int rpoMinutos, String resultado) {}
}
