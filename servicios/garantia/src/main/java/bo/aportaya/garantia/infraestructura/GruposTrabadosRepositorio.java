package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.ReemplazoVivo;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Los grupos con al menos un expediente ABIERTO por falta de pago. El estado que cuenta es el corriente (la ultima fila del
 * historial): {@code registro.estado} es el de cuando se detecto y no se mueve.
 */
@Component
public class GruposTrabadosRepositorio {

    private static final String ABIERTOS =
            """
            WITH abiertos AS (
                SELECT r.id, r.grupo_id, r.usuario_id, r.detectado_en, r.dias_mora_al_detectar, r.afecto_a_la_entrega
                  FROM garantia.registro_incumplimiento r
                  LEFT JOIN LATERAL (
                       SELECT h.estado_nuevo FROM garantia.historial_estado_incumplimiento h
                        WHERE h.registro_id = r.id ORDER BY h.fecha_hora DESC, h.id DESC LIMIT 1) ult ON TRUE
                 WHERE r.tipo IN ('ABANDONO_DE_GRUPO', 'APORTE_ATRASADO', 'APORTE_IMPAGO', 'APORTE_PARCIAL',
                                  'BENEFICIARIO_NO_CONTINUA_APORTANDO', 'PAGO_RECHAZADO_O_REVERSADO')
                   AND COALESCE(ult.estado_nuevo, r.estado)
                       NOT IN ('SUBSANADO', 'CASTIGADO_INCOBRABLE', 'ANULADO_POR_ERROR', 'PRESCRITO'))
            """;
    private static final String PAGINA = ABIERTOS
            + """
            SELECT grupo_id, min(detectado_en) AS desde FROM abiertos
             GROUP BY grupo_id ORDER BY min(detectado_en), grupo_id LIMIT ? OFFSET ?
            """;
    private static final String CUENTA = ABIERTOS + "SELECT count(DISTINCT grupo_id) FROM abiertos";
    private static final String DEL_GRUPO = ABIERTOS
            + """
            SELECT id, detectado_en, dias_mora_al_detectar, afecto_a_la_entrega
              FROM abiertos WHERE grupo_id = ?::uuid ORDER BY detectado_en, id LIMIT 200
            """;

    public record Abierto(UUID expedienteId, OffsetDateTime detectadoEn, int diasAlDetectar, boolean frenaLaEntrega) {}

    /** Primero el que lleva mas tiempo trabado; el id desempata. */
    public List<UUID> pagina(DSLContext dsl, int limite, int desplazamiento) {
        return dsl.fetch(PAGINA, limite, desplazamiento).map(f -> f.get("grupo_id", UUID.class));
    }

    public long contar(DSLContext dsl) {
        return dsl.fetchOne(CUENTA).get(0, Long.class);
    }

    public List<Abierto> delGrupo(DSLContext dsl, UUID grupoId) {
        return dsl.fetch(DEL_GRUPO, grupoId)
                .map(f -> new Abierto(
                        f.get("id", UUID.class),
                        f.get("detectado_en", OffsetDateTime.class),
                        f.get("dias_mora_al_detectar", Integer.class),
                        f.get("afecto_a_la_entrega", Boolean.class)));
    }

    /** El ultimo reemplazo que no termino mal: el que hay que mirar. */
    public Optional<ReemplazoVivo> reemplazoDe(DSLContext dsl, UUID expedienteId) {
        return dsl.fetchOptional(
                        """
                        SELECT id, estado FROM garantia.reemplazo_participante
                         WHERE registro_id = ?::uuid AND estado <> 'FALLIDO' ORDER BY fecha DESC, id DESC LIMIT 1
                        """,
                        expedienteId)
                .map(f -> new ReemplazoVivo(f.get("id", UUID.class), f.get("estado", String.class)));
    }
}
