package bo.aportaya.aportes.infraestructura;

import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M4 · la preferencia de pago automatico (una por participante) y las cuotas que la tienen encendida y ya vencieron.
 * Solo LEE obligaciones: el cobro lo hace {@code CU21PagarConSaldo}, que es el unico camino que mueve el saldo de una cuota.
 */
@Component
public class PagoAutomaticoRepositorio {

    /** Con que empieza la clave de un pago automatico; sigue el dia. La de una persona es un UUID y nunca empieza asi. */
    public static final String CLAVE = "auto:";

    /** Una cuota con el pago automatico encendido, vencida (fecha limite de pago cumplida) y con saldo pendiente. */
    public record Candidata(
            UUID obligacionId,
            UUID participanteId,
            UUID periodoId,
            Dinero pendiente,
            UUID encendidoPor,
            LocalDate vencimiento) {

        public Cursor lugar() {
            return new Cursor(vencimiento, obligacionId);
        }
    }

    /** Hasta donde llego el lote anterior, en el orden de {@link #vencidas}. */
    public record Cursor(LocalDate vencimiento, UUID obligacionId) {
        public static final Cursor INICIO = new Cursor(LocalDate.EPOCH, new UUID(0, 0));
    }

    /** Como esta guardada la preferencia de una participacion. */
    public record Preferencia(boolean activo, UUID encendidoPor) {}

    /**
     * Enciende o apaga la preferencia; idempotente (la fila es unica por participante). Encendida, queda quien la encendio.
     *
     * @return si cambio algo. Dos veces lo mismo, seguidas o a la vez, es un solo cambio.
     */
    public boolean fijar(DSLContext dsl, UUID participanteId, boolean activo, UUID persona) {
        return dsl.execute(
                        """
                INSERT INTO aportes.preferencia_pago_automatico AS p (id, participante_id, activo, encendido_por, actualizado_en)
                VALUES (?, ?, ?, ?, now())
                ON CONFLICT (participante_id)
                DO UPDATE SET activo = EXCLUDED.activo, encendido_por = EXCLUDED.encendido_por, actualizado_en = now()
                 WHERE (p.activo, p.encendido_por) IS DISTINCT FROM (EXCLUDED.activo, EXCLUDED.encendido_por)
                """,
                        UUID.randomUUID(),
                        participanteId,
                        activo,
                        activo ? persona : null)
                > 0;
    }

    /** Si ESA persona lo tiene encendido: lo que encendio quien tenia antes la participacion no vale para ella. */
    public boolean encendidoPor(DSLContext dsl, UUID participanteId, UUID persona) {
        return !dsl.fetch(
                        """
                        SELECT 1 FROM aportes.preferencia_pago_automatico
                         WHERE participante_id = ? AND activo AND encendido_por = ?
                        """,
                        participanteId,
                        persona)
                .isEmpty();
    }

    /**
     * La preferencia, tomando la fila: hasta que termine esta transaccion nadie la apaga ni la cambia, y si alguien lo esta haciendo
     * se espera y se lee lo que dejo.
     */
    public Optional<Preferencia> tomar(DSLContext dsl, UUID participanteId) {
        return dsl.fetchOptional(
                        """
                        SELECT activo, encendido_por FROM aportes.preferencia_pago_automatico
                         WHERE participante_id = ? FOR UPDATE
                        """,
                        participanteId)
                .map(f -> new Preferencia(f.get("activo", Boolean.class), f.get("encendido_por", UUID.class)));
    }

    /** {@link #tomar}, tambien la primera vez: si no hay fila la crea apagada. Dos primeras veces juntas esperan una a la otra. */
    public Preferencia tomarOCrear(DSLContext dsl, UUID participanteId) {
        dsl.execute(
                """
                INSERT INTO aportes.preferencia_pago_automatico (id, participante_id, activo, actualizado_en)
                VALUES (?, ?, false, now()) ON CONFLICT (participante_id) DO NOTHING
                """,
                UUID.randomUUID(),
                participanteId);
        return tomar(dsl, participanteId).orElseThrow();
    }

    /** Si ESA persona lo tiene encendido, con la fila tomada ({@link #tomar}). */
    public boolean tomarSiSigueEncendidaPor(DSLContext dsl, UUID participanteId, UUID persona) {
        return tomar(dsl, participanteId)
                .filter(p -> p.activo() && persona.equals(p.encendidoPor()))
                .isPresent();
    }

    /** Si la cuota todavia se debe: la persona pudo pagarla a mano despues de que empezo la tanda. */
    public boolean siguePendiente(DSLContext dsl, UUID obligacionId) {
        return !dsl.fetch(
                        """
                        SELECT 1 FROM aportes.obligacion_aporte
                         WHERE id = ? AND estado IN ('PENDIENTE', 'PAGADO_PARCIAL') AND saldo_pendiente > 0
                        """,
                        obligacionId)
                .isEmpty();
    }

    /**
     * Una participacion a la que se le apago. El grupo lo dice su ultima cuota. La persona es quien lo encendio; en las filas
     * anteriores a esa columna, quien hizo su ultimo pago con saldo. Lo que no se sabe va {@code null}.
     */
    public record Apagada(UUID participanteId, UUID grupoId, UUID usuarioId) {}

    /**
     * Apaga las encendidas y devuelve SOLO las que apago esta corrida: otra replica u otra corrida no encuentra ninguna. Deja quien la
     * habia encendido: apagada, ese dato no vale para cobrar.
     */
    public List<Apagada> apagarTodas(DSLContext dsl) {
        return dsl.fetch(
                        """
                        UPDATE aportes.preferencia_pago_automatico p
                           SET activo = false, actualizado_en = now()
                         WHERE p.activo
                        RETURNING p.participante_id,
                                  (SELECT o.grupo_id FROM aportes.obligacion_aporte o
                                    WHERE o.participante_id = p.participante_id
                                    ORDER BY o.fecha_vencimiento DESC, o.id LIMIT 1) AS grupo_id,
                                  COALESCE(p.encendido_por, (SELECT pg.registrado_por FROM aportes.pago pg
                                     JOIN aportes.obligacion_aporte o ON o.id = pg.obligacion_id
                                    WHERE o.participante_id = p.participante_id AND pg.canal = 'BILLETERA_MOVIL'
                                      AND pg.registrado_por IS NOT NULL
                                    ORDER BY pg.fecha_hora_pago DESC, pg.id LIMIT 1)) AS usuario_id
                        """)
                .map(f -> new Apagada(
                        f.get("participante_id", UUID.class),
                        f.get("grupo_id", UUID.class),
                        f.get("usuario_id", UUID.class)));
    }

    /** Si un pago rechazado lo pidio el proceso, y si ese rechazo se le avisa a la persona. */
    public record Rechazo(boolean automatico, boolean avisar) {}

    /**
     * Uno que pidio la persona se avisa siempre. De los automaticos de una cuota, el primero que falla y el primero que se rechaza
     * desde el ultimo dia de gracia: los del medio se repiten cada dia y no le dicen nada nuevo. Cuenta cuando se rechaza y no
     * cuando se pidio, porque la respuesta puede llegar dias despues.
     */
    public Rechazo rechazo(DSLContext dsl, UUID pagoId, LocalDate hoy) {
        return dsl.fetchOne(
                        """
                        SELECT a.automatico,
                               NOT a.automatico
                               OR antes.ultimo IS NULL
                               OR (?::date >= o.fecha_fin_gracia AND antes.ultimo < o.fecha_fin_gracia) AS avisar
                          FROM (SELECT p.id, p.obligacion_id, p.clave_idempotencia,
                                       COALESCE(p.clave_idempotencia LIKE ? || '%', false) AS automatico
                                  FROM aportes.pago p WHERE p.id = ?) a
                          JOIN aportes.obligacion_aporte o ON o.id = a.obligacion_id
                          CROSS JOIN LATERAL (
                                SELECT max((h.fecha_hora AT TIME ZONE 'America/La_Paz')::date) AS ultimo
                                  FROM aportes.pago otro JOIN aportes.historial_estado_pago h ON h.pago_id = otro.id
                                 WHERE otro.obligacion_id = a.obligacion_id AND otro.id <> a.id
                                   AND otro.clave_idempotencia LIKE ? || '%' AND h.estado_nuevo = 'RECHAZADO') antes
                        """,
                        hoy, CLAVE, pagoId, CLAVE)
                .map(f -> new Rechazo(f.get("automatico", Boolean.class), f.get("avisar", Boolean.class)));
    }

    /** Las que siguen a {@code desde} y a las que hoy todavia no se les pidio: el intento es uno por dia, aunque se haya rechazado. */
    public List<Candidata> vencidas(DSLContext dsl, LocalDate hoy, Cursor desde, int cuantas) {
        return dsl.fetch(
                        """
                        SELECT o.id, o.participante_id, o.periodo_id, o.saldo_pendiente, o.moneda, p.encendido_por,
                               o.fecha_vencimiento
                          FROM aportes.obligacion_aporte o
                          JOIN aportes.preferencia_pago_automatico p ON p.participante_id = o.participante_id
                         WHERE p.activo
                           AND p.encendido_por IS NOT NULL
                           AND o.tipo = 'APORTE_PERIODICO'
                           AND o.estado IN ('PENDIENTE', 'PAGADO_PARCIAL')
                           AND o.fecha_vencimiento <= ?
                           AND o.fecha_fin_gracia >= ?
                           AND o.saldo_pendiente > 0
                           AND (o.fecha_vencimiento, o.id) > (?, ?)
                           AND NOT EXISTS (SELECT 1 FROM aportes.pago de_hoy
                                            WHERE de_hoy.obligacion_id = o.id AND de_hoy.clave_idempotencia = ?)
                        """
                                + PagoEnProcesoRepositorio.SIN_PAGO_EN_PROCESO
                                + """
                         ORDER BY o.fecha_vencimiento, o.id LIMIT ?
                        """,
                        hoy,
                        hoy,
                        desde.vencimiento(),
                        desde.obligacionId(),
                        CLAVE + hoy,
                        cuantas)
                .map(f -> new Candidata(
                        f.get("id", UUID.class),
                        f.get("participante_id", UUID.class),
                        f.get("periodo_id", UUID.class),
                        Dinero.de(
                                f.get("saldo_pendiente", BigDecimal.class),
                                Moneda.valueOf(f.get("moneda", String.class).trim())),
                        f.get("encendido_por", UUID.class),
                        f.get("fecha_vencimiento", LocalDate.class)));
    }
}
