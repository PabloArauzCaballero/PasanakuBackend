package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.dominio.RecaudoDelPeriodo;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio.Obligacion;
import bo.aportaya.aportes.infraestructura.RecaudoRepositorio;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * EJEC-20 · {@code aportes.periodo_recaudado} (motivo {@code COMPLETO}) por el outbox, en la MISMA transaccion del pago que
 * completa el recaudo del periodo ({@code contratos/pactos/aportes-entregas-periodo-recaudado.json}).
 *
 * <p>Sale <b>una vez por transicion</b> de incompleto a completo, nunca por pago:
 *
 * <ol>
 *   <li>{@link #antes} toma un candado transaccional POR PERIODO ({@code pg_advisory_xact_lock}) y mide el faltante. El
 *       candado va DESPUES del de la fila de la obligacion y nadie toma una fila con el candado del periodo en la mano:
 *       no hay ciclo. Sin el, los dos ultimos pagos concurrentes de cuotas distintas se ven pendientes uno al otro y el
 *       aviso no sale nunca.
 *   <li>{@link #siSeCompleto} vuelve a medir con el pago ya escrito y emite solo si antes faltaba y ahora no.
 * </ol>
 *
 * <p>El reintento del mismo pago no llega aca (CU-21 devuelve el original por la clave). Si una reversa (CU-14) devuelve
 * una cuota a pendiente y otro pago la completa de nuevo, es otra transicion y sale otro aviso: el pacto lo admite y
 * {@code entregas} fondea una sola vez por turno. El evento NO lleva importes: {@code entregas} vuelve a preguntar el
 * recaudo al dueño antes de fondear (regla 98.4.2).
 */
final class AvisoDePeriodoRecaudado {

    static final String TIPO = "aportes.periodo_recaudado";
    static final String AGREGADO = "periodo";
    static final String MOTIVO_COMPLETO = "COMPLETO";
    private static final String APORTE_PERIODICO = "APORTE_PERIODICO";

    private final RecaudoRepositorio recaudos;
    private final Outbox outbox;

    AvisoDePeriodoRecaudado(RecaudoRepositorio recaudos, Outbox outbox) {
        this.recaudos = recaudos;
        this.outbox = outbox;
    }

    /** {@code true} si el periodo de la obligacion ya estaba completo (o si el pago no puede completarlo). */
    boolean antes(DSLContext dsl, Obligacion obligacion) {
        if (!APORTE_PERIODICO.equals(obligacion.tipo())) {
            // Un recargo o un concepto aparte no es parte del pozo: no completa ni descompleta el periodo.
            return true;
        }
        return completoConCandado(dsl, obligacion.periodoId());
    }

    /** Toma el candado del periodo y mira si su recaudo esta completo. */
    boolean completoConCandado(DSLContext dsl, UUID periodoId) {
        dsl.execute("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "aportes.periodo_recaudado:" + periodoId);
        return completo(dsl, periodoId);
    }

    /** Con el pago ya escrito: emite el aviso si este pago fue el que completo el periodo. */
    void siSeCompleto(
            DSLContext dsl, boolean estabaCompleto, Obligacion obligacion, UUID correlationId, OffsetDateTime ahora) {
        if (estabaCompleto || !completo(dsl, obligacion.periodoId())) {
            return;
        }
        outbox.emitir(dsl, evento(obligacion.periodoId(), obligacion.grupoId(), correlationId, ahora));
    }

    /** El payload EXACTO del pacto: cuatro campos, sin importes ni datos de personas. */
    static EventoDominio evento(UUID periodoId, UUID grupoId, UUID correlationId, OffsetDateTime ahora) {
        return new EventoDominio(
                TIPO,
                AGREGADO,
                periodoId,
                Map.of(
                        "periodoId",
                        periodoId.toString(),
                        "grupoId",
                        grupoId.toString(),
                        "motivo",
                        MOTIVO_COMPLETO,
                        "ocurridoEn",
                        ahora.withOffsetSameInstant(ZoneOffset.UTC).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)),
                correlationId);
    }

    private boolean completo(DSLContext dsl, UUID periodoId) {
        var fila = recaudos.obligacionesDelPeriodo(dsl, periodoId);
        return !fila.obligaciones().isEmpty()
                && RecaudoDelPeriodo.calcular(fila.moneda(), fila.obligaciones())
                        .faltante()
                        .esCero();
    }
}
