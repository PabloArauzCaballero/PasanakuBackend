package bo.aportaya.garantia.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * La deuda con el fondo que dejo la cobertura de UNA cuota, y su abono (ADR-056). El abono es append-only: una reversa
 * no lo toca, se anota como contra-movimiento del fondo y la deuda vuelve a deberse.
 */
@Component
public class DeudaDeLaCuotaRepositorio {

    public record Deuda(UUID id, UUID grupoId, Dinero saldo, int version) {}

    public record Abono(UUID deudaId, Dinero monto) {}

    /** Con candado. La deuda de otra cuota o de otro grupo de la misma persona no se toca. */
    public Optional<Deuda> bloquear(DSLContext dsl, UUID obligacionId) {
        return dsl.fetchOptional(
                        """
                        SELECT d.id, d.grupo_id, d.saldo_actual, d.moneda, d.version
                          FROM garantia.deuda_participante d
                          JOIN garantia.cobertura_incumplimiento c ON c.id = d.cobertura_id
                         WHERE c.obligacion_id = ? AND d.acreedor = 'FONDO_GARANTIA'
                           FOR UPDATE OF d
                        """,
                        obligacionId)
                .map(f -> new Deuda(
                        f.get("id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        Dinero.de(
                                f.get("saldo_actual", BigDecimal.class),
                                Moneda.valueOf(f.get("moneda", String.class).trim())),
                        f.get("version", Integer.class)));
    }

    public boolean marcado(DSLContext dsl, UUID id, String consumidor) {
        return !dsl.fetch(
                        "SELECT 1 FROM garantia.evento_consumido WHERE id_evento = ? AND consumidor = ?",
                        id,
                        consumidor)
                .isEmpty();
    }

    public Optional<Abono> abonoPorClave(DSLContext dsl, String clave) {
        return dsl.fetchOptional(
                        """
                        SELECT a.deuda_id, a.monto, d.moneda
                          FROM garantia.abono_recuperacion a
                          JOIN garantia.deuda_participante d ON d.id = a.deuda_id
                         WHERE a.clave_idempotencia = ?
                        """,
                        clave)
                .map(f -> new Abono(
                        f.get("deuda_id", UUID.class),
                        Dinero.de(
                                f.get("monto", BigDecimal.class),
                                Moneda.valueOf(f.get("moneda", String.class).trim()))));
    }

    /** La cuota cuya cobertura dejo esta deuda. */
    public Optional<UUID> cuotaDe(DSLContext dsl, UUID deudaId) {
        return dsl.fetchOptional(
                        """
                        SELECT c.obligacion_id FROM garantia.deuda_participante d
                          JOIN garantia.cobertura_incumplimiento c ON c.id = d.cobertura_id
                         WHERE d.id = ?
                        """,
                        deudaId)
                .map(f -> f.get(0, UUID.class));
    }

    /** El abono revertido vuelve a deberse. */
    public void reabrir(DSLContext dsl, UUID deudaId, Dinero monto) {
        dsl.execute(
                """
                UPDATE garantia.deuda_participante
                   SET saldo_actual = saldo_actual + ?, total_abonado = total_abonado - ?,
                       estado = CASE WHEN estado = 'PAGADA' THEN 'VIGENTE' ELSE estado END, version = version + 1
                 WHERE id = ?
                """,
                monto.monto(),
                monto.monto(),
                deudaId);
    }
}
