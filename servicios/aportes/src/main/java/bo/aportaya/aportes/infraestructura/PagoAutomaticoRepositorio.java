package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M4 · la preferencia de pago automatico (una por participante) y las cuotas que la tienen encendida y ya vencieron.
 * Solo LEE obligaciones: el cobro lo hace {@code CU21PagarConSaldo}, que es el unico camino que mueve el saldo de una cuota.
 */
@Component
public class PagoAutomaticoRepositorio {

    /** Una cuota con el pago automatico encendido, vencida (fecha limite de pago cumplida) y con saldo pendiente. */
    public record Candidata(UUID obligacionId, UUID participanteId, UUID periodoId, Dinero pendiente) {}

    /** Enciende o apaga la preferencia; idempotente (la fila es unica por participante). */
    public void fijar(DSLContext dsl, UUID participanteId, boolean activo) {
        dsl.execute(
                """
                INSERT INTO aportes.preferencia_pago_automatico (id, participante_id, activo, actualizado_en)
                VALUES (?, ?, ?, now())
                ON CONFLICT (participante_id)
                DO UPDATE SET activo = EXCLUDED.activo, actualizado_en = now()
                """,
                UUID.randomUUID(),
                participanteId,
                activo);
    }

    /** La preferencia guardada; vacio si la persona nunca la toco (equivale a apagada). */
    public java.util.Optional<Boolean> activo(DSLContext dsl, UUID participanteId) {
        return dsl.fetchOptional(
                        "SELECT activo FROM aportes.preferencia_pago_automatico WHERE participante_id = ?",
                        participanteId)
                .map(f -> f.get("activo", Boolean.class));
    }

    /** Cuando se toco la preferencia por ultima vez; vacio si nunca. */
    public java.util.Optional<java.time.Instant> cambiadaEn(DSLContext dsl, UUID participanteId) {
        return dsl.fetchOptional(
                        "SELECT actualizado_en FROM aportes.preferencia_pago_automatico WHERE participante_id = ?",
                        participanteId)
                .map(f ->
                        f.get("actualizado_en", java.time.OffsetDateTime.class).toInstant());
    }

    public List<Candidata> vencidas(DSLContext dsl, LocalDate hoy) {
        return dsl.fetch(
                        """
                        SELECT o.id, o.participante_id, o.periodo_id, o.saldo_pendiente, o.moneda
                          FROM aportes.obligacion_aporte o
                          JOIN aportes.preferencia_pago_automatico p ON p.participante_id = o.participante_id
                         WHERE p.activo
                           AND o.tipo = 'APORTE_PERIODICO'
                           AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL')
                           AND o.fecha_vencimiento <= ?
                           AND o.saldo_pendiente > 0
                         ORDER BY o.fecha_vencimiento, o.id
                        """,
                        hoy)
                .map(f -> new Candidata(
                        f.get("id", UUID.class),
                        f.get("participante_id", UUID.class),
                        f.get("periodo_id", UUID.class),
                        Dinero.de(
                                f.get("saldo_pendiente", BigDecimal.class),
                                Moneda.valueOf(f.get("moneda", String.class).trim()))));
    }
}
