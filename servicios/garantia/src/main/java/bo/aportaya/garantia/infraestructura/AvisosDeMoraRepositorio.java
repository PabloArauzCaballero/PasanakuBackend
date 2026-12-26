package bo.aportaya.garantia.infraestructura;

import bo.aportaya.garantia.dominio.EsperaDelAviso;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** R-GAR-24 · la cola propia de los avisos de mora: una fila por cuota, con lo que falta para resolverla. */
@Repository
public class AvisosDeMoraRepositorio {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String POR_CONFIRMAR = "POR_CONFIRMAR";
    public static final String AVISADO = "AVISADO";
    public static final String YA_NO_SE_DEBE = "YA_NO_SE_DEBE";
    public static final String YA_TENIA_EXPEDIENTE = "YA_TENIA_EXPEDIENTE";

    public record AvisoDeMora(
            UUID id,
            UUID obligacionId,
            UUID correlationId,
            UUID grupoId,
            UUID periodoId,
            UUID cupoId,
            UUID participanteId,
            UUID registroId,
            String estado,
            int intentos) {

        public boolean abierto() {
            return PENDIENTE.equals(estado) || POR_CONFIRMAR.equals(estado);
        }
    }

    /** Una cuota que se habia dejado de deber y se avisa otra vez vuelve a la cola; lo demas queda como estaba. */
    public void recibir(DSLContext dsl, AvisoDeMora a, UUID eventoId, OffsetDateTime ahora) {
        dsl.execute(
                """
                INSERT INTO garantia.aviso_de_mora AS v
                    (id, obligacion_id, evento_id, correlation_id, grupo_id, periodo_id, cupo_id, participante_id, estado,
                     intentos, proximo_intento_en, recibido_en, actualizado_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDIENTE', 0,
                        ?::timestamptz, ?::timestamptz, ?::timestamptz)
                ON CONFLICT (obligacion_id) DO UPDATE
                   SET estado = 'PENDIENTE', evento_id = EXCLUDED.evento_id, correlation_id = EXCLUDED.correlation_id,
                       registro_id = NULL, espera = NULL, esperando_desde = NULL, intentos = 0,
                       proximo_intento_en = EXCLUDED.proximo_intento_en, actualizado_en = EXCLUDED.actualizado_en
                 WHERE v.estado = 'YA_NO_SE_DEBE'
                """,
                a.id(),
                a.obligacionId(),
                eventoId,
                a.correlationId(),
                a.grupoId(),
                a.periodoId(),
                a.cupoId(),
                a.participanteId(),
                ahora,
                ahora,
                ahora);
    }

    public Optional<AvisoDeMora> deLaCuota(DSLContext dsl, UUID obligacionId) {
        return dsl.fetchOptional("SELECT * FROM garantia.aviso_de_mora WHERE obligacion_id = ?", obligacionId)
                .map(AvisosDeMoraRepositorio::leer);
    }

    /** Toma los que ya toca retomar y los corre hasta {@code prestadosHasta}: otra copia del trabajo no los ve mientras tanto. */
    public List<AvisoDeMora> tomar(DSLContext dsl, OffsetDateTime ahora, OffsetDateTime prestadosHasta, int tanda) {
        return dsl.fetch(
                        """
                        UPDATE garantia.aviso_de_mora v
                           SET proximo_intento_en = ?::timestamptz
                         WHERE v.id IN (SELECT id FROM garantia.aviso_de_mora
                                         WHERE estado IN ('PENDIENTE', 'POR_CONFIRMAR') AND proximo_intento_en <= ?::timestamptz
                                         ORDER BY proximo_intento_en, id LIMIT ? FOR UPDATE SKIP LOCKED)
                        RETURNING v.*
                        """,
                        prestadosHasta,
                        ahora,
                        tanda)
                .map(AvisosDeMoraRepositorio::leer);
    }

    /** Con el candado de la fila, si sigue como se la leyo. Vacio: otro ya la resolvio. */
    public Optional<AvisoDeMora> bloquear(DSLContext dsl, UUID id, String estado) {
        return dsl.fetchOptional(
                        "SELECT * FROM garantia.aviso_de_mora WHERE id = ? AND estado = ? FOR UPDATE", id, estado)
                .map(AvisosDeMoraRepositorio::leer);
    }

    public void pasarA(DSLContext dsl, UUID id, String estado, UUID registroId, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE garantia.aviso_de_mora
                   SET estado = ?, registro_id = ?, espera = NULL, esperando_desde = NULL, actualizado_en = ?::timestamptz
                 WHERE id = ?
                """,
                estado,
                registroId,
                ahora,
                id);
    }

    /** Desde cuando espera se conserva entre intentos: es lo que mira la alarma. Una gracia que corre no cuenta como demora. */
    public void esperar(
            DSLContext dsl, AvisoDeMora a, EsperaDelAviso espera, OffsetDateTime hasta, OffsetDateTime ahora) {
        dsl.execute(
                """
                UPDATE garantia.aviso_de_mora
                   SET espera = ?, proximo_intento_en = ?::timestamptz, intentos = intentos + 1,
                       actualizado_en = ?::timestamptz,
                       esperando_desde = CASE WHEN ? THEN NULL ELSE COALESCE(esperando_desde, ?::timestamptz) END
                 WHERE id = ? AND estado = ?
                """,
                espera.name(),
                hasta,
                ahora,
                espera == EsperaDelAviso.GRACIA,
                ahora,
                a.id(),
                a.estado());
    }

    /** Ese expediente se abrio solo y todavia no se confirmo que la cuota se debe: ni se muestra ni se avisa. */
    public static boolean sinConfirmar(DSLContext dsl, UUID expedienteId) {
        return Boolean.TRUE.equals(dsl.fetchValue("SELECT garantia.fn_gar_sin_confirmar(?)", expedienteId));
    }

    private static AvisoDeMora leer(Record f) {
        return new AvisoDeMora(
                f.get("id", UUID.class),
                f.get("obligacion_id", UUID.class),
                f.get("correlation_id", UUID.class),
                f.get("grupo_id", UUID.class),
                f.get("periodo_id", UUID.class),
                f.get("cupo_id", UUID.class),
                f.get("participante_id", UUID.class),
                f.get("registro_id", UUID.class),
                f.get("estado", String.class),
                f.get("intentos", Integer.class));
    }
}
