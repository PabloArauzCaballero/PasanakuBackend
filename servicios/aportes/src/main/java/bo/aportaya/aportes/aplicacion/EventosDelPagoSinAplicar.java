package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PagoSinAplicarRepositorio.PagoSinAplicar;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * Lo que se avisa de un pago sin aplicar, siempre en la transaccion que lo registra o lo resuelve (outbox).
 *
 * <ul>
 *   <li>Para el mayor: {@code pago_por_aplicar_registrado} propone el asiento (la plata entro a la custodia y se la debemos a
 *       alguien) y {@code pago_por_aplicar_reversada} lo deshace; el sufijo es el que núcleo reconoce como contra-asiento.
 *   <li>Para la persona: {@code pago_sin_aplicar} y {@code pago_sin_aplicar_resuelto}. Solo si se sabe quien pago.
 * </ul>
 */
final class EventosDelPagoSinAplicar {

    static final String REGISTRADO = "aportes.pago_por_aplicar_registrado";
    static final String REVERSADO = "aportes.pago_por_aplicar_reversada";
    static final String SIN_APLICAR = "aportes.pago_sin_aplicar";
    static final String RESUELTO = "aportes.pago_sin_aplicar_resuelto";

    private static final String CERO = "0.00";

    private final Outbox outbox;

    EventosDelPagoSinAplicar(Outbox outbox) {
        this.outbox = outbox;
    }

    void registrado(DSLContext dsl, PagoSinAplicar p, UUID traza) {
        p.monto().ifPresent(monto -> asiento(dsl, REGISTRADO, p.id(), monto, false, traza));
        if (p.monto().isEmpty() || p.ordenId().isEmpty() || p.usuarioId().isEmpty()) {
            return;
        }
        outbox.emitir(
                dsl,
                new EventoDominio(
                        SIN_APLICAR,
                        "orden_cobro",
                        p.ordenId().get(),
                        Map.of(
                                "ordenId", p.ordenId().get().toString(),
                                "obligacionId", p.obligacionId().orElseThrow().toString(),
                                "usuarioId", p.usuarioId().get().toString(),
                                "monto", p.monto().get().toString(),
                                "moneda", p.monto().get().moneda().name(),
                                "ocurridoEn", p.recibidoEn().toString()),
                        traza));
    }

    /** Se acredito a la cuota: el cobro de siempre lleva su propio asiento, asi que el provisorio se deshace. */
    void aplicado(DSLContext dsl, PagoSinAplicar p, OffsetDateTime ahora, UUID traza) {
        asiento(dsl, REVERSADO, p.id(), p.monto().orElseThrow(), true, traza);
        outbox.emitir(
                dsl,
                new EventoDominio(
                        RESUELTO,
                        "orden_cobro",
                        p.ordenId().orElseThrow(),
                        Map.of(
                                "ordenId", p.ordenId().get().toString(),
                                "usuarioId", p.usuarioId().orElseThrow().toString(),
                                "resultado", "APLICADO",
                                "ocurridoEn", ahora.toString()),
                        traza));
    }

    /** Dos personas confirmaron que esa plata no entro: era un aviso repetido. */
    void anulado(DSLContext dsl, PagoSinAplicar p, UUID traza) {
        p.monto().ifPresent(monto -> asiento(dsl, REVERSADO, p.id(), monto, true, traza));
    }

    private void asiento(DSLContext dsl, String tipo, UUID id, Dinero monto, boolean inverso, UUID traza) {
        outbox.emitir(
                dsl,
                new EventoDominio(
                        tipo,
                        "pago_sin_aplicar",
                        id,
                        Map.of(
                                "pagoSinAplicarId",
                                id.toString(),
                                "asiento",
                                Map.of(
                                        "origenTipo",
                                        "PAGO",
                                        "origenId",
                                        id.toString(),
                                        "partidas",
                                        List.of(
                                                partida("CUSTODIA_DE_PAGOS", monto, !inverso),
                                                partida("PAGOS_POR_APLICAR", monto, inverso)))),
                        traza));
    }

    private static Map<String, Object> partida(String cuenta, Dinero monto, boolean alDebe) {
        return Map.of(
                "cuenta",
                cuenta,
                "debe",
                alDebe ? monto.toString() : CERO,
                "haber",
                alDebe ? CERO : monto.toString(),
                "moneda",
                monto.moneda().name());
    }
}
