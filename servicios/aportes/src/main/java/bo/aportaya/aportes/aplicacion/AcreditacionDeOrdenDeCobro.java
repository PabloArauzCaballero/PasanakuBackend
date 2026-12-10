package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.dominio.RepartoDelPagoTardio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * H3.S1.M3 · lo que pasa con una orden de cobro cuando la pasarela confirma el pago por webhook firmado: la orden pasa a
 * PAGADA y el cobro se registra por {@link CU21CobrarAporte}, que en la MISMA transacción deja el aviso
 * {@code aportes.aporte_cobrado} en la bandeja de salida (outbox) para que {@code nucleo-financiero} lo asiente.
 *
 * <p>El cobro lleva la clave {@code orden:<id>}: aunque el webhook se procese dos veces, el pago es uno solo.
 * La orden se marca pagada con su precondición de vigencia ANTES de aplicar, y desde ahí el dinero no se descarta jamás
 * (H3.S1.M6): si la cuota lo admite va entero a la cuota; si llegó tarde (la cuota ya no lo admite) se reparte con
 * {@link RepartoDelPagoTardio}: deuda con el fondo, cuota pendiente y, lo que sobre, a favor de la persona.
 */
@Component
public class AcreditacionDeOrdenDeCobro {

    public record Resultado(boolean aplicada, UUID pagoId, String motivo) {}

    private final OrdenCobroRepositorio ordenes;
    private final ObligacionRepositorio obligaciones;
    private final CU21CobrarAporte cobro;
    private final Outbox outbox;
    private final DeudaConElFondo deudaConElFondo;

    public AcreditacionDeOrdenDeCobro(
            OrdenCobroRepositorio ordenes,
            ObligacionRepositorio obligaciones,
            CU21CobrarAporte cobro,
            Outbox outbox,
            DeudaConElFondo deudaConElFondo) {
        this.ordenes = ordenes;
        this.obligaciones = obligaciones;
        this.cobro = cobro;
        this.outbox = outbox;
        this.deudaConElFondo = deudaConElFondo;
    }

    public Optional<Orden> orden(DSLContext dsl, String referencia) {
        return ordenes.porReferencia(dsl, referencia);
    }

    public Resultado aplicar(DSLContext dsl, Orden orden, Optional<Dinero> pagado, OffsetDateTime ahora) {
        if (pagado.isEmpty()
                || pagado.get().monto().compareTo(orden.monto()) != 0
                || !pagado.get().moneda().name().equals(orden.moneda())) {
            return new Resultado(false, null, "el monto o la moneda no coinciden con la orden");
        }
        if (orden.usuarioPagadorId() == null) {
            return new Resultado(false, null, "la orden no declara quien paga");
        }
        var obligacion = obligaciones.ver(dsl, orden.obligacionId());
        if (obligacion.isEmpty()) {
            return new Resultado(false, null, "la obligacion no existe");
        }
        if (!ordenes.marcarPagadaSiVigente(dsl, orden.id(), ahora)) {
            return new Resultado(false, null, "la orden esta vencida o ya no esta abierta");
        }
        // Desde aca el dinero YA entro (webhook firmado, monto exacto, orden vigente): nada de lo que sigue puede
        // dejarlo sin
        // aplicar. En el caso normal (la cuota admite el pago) va entero a la cuota, como siempre.
        var ob = obligacion.get();
        Dinero pendiente = admiteCobro(ob.estado())
                ? ob.saldo().pendiente()
                : Dinero.cero(pagado.get().moneda());
        var ctx = ContextoSesion.de(
                orden.usuarioPagadorId(),
                "PARTICIPANTE",
                new Traza(UUID.randomUUID().toString()));
        if (!pagado.get().esMayorQue(pendiente)) {
            return new Resultado(true, cobrar(orden, ob, pagado.get(), ctx), null);
        }
        return aplicarTardio(dsl, orden, ob, pagado.get(), pendiente, ctx);
    }

    /**
     * H3.S1.M6 · el pago ya no cabe en la cuota: se reparte (fondo, cuota, a favor) y NADA se descarta. La parte de la cuota
     * pasa por {@link CU21CobrarAporte}; las otras dos salen como {@code aporte_cobrado} con su {@code tipo} (el destino que
     * {@code nucleo-financiero} asienta por QR) y un {@code pagoId} derivado de la orden, de modo que un reintento no duplica.
     */
    private Resultado aplicarTardio(
            DSLContext dsl,
            Orden orden,
            ObligacionRepositorio.Obligacion ob,
            Dinero pagado,
            Dinero pendiente,
            ContextoSesion ctx) {
        var moneda = pagado.moneda();
        Dinero deuda =
                deudaConElFondo.de(ob.participanteId(), ob.grupoId(), moneda).orElse(Dinero.cero(moneda));
        var reparto = RepartoDelPagoTardio.repartir(pagado, deuda, pendiente);
        UUID pagoId = reparto.aCuota().esCero() ? null : cobrar(orden, ob, reparto.aCuota(), ctx);
        if (!reparto.aFondo().esCero()) {
            outbox.emitir(dsl, aviso(orden, ob, reparto.aFondo(), TIPO_RECUPERACION_FONDO, ctx));
        }
        if (!reparto.aFavor().esCero()) {
            outbox.emitir(dsl, aviso(orden, ob, reparto.aFavor(), TIPO_A_FAVOR, ctx));
        }
        return new Resultado(true, pagoId, null);
    }

    private UUID cobrar(Orden orden, ObligacionRepositorio.Obligacion ob, Dinero monto, ContextoSesion ctx) {
        return cobro.acreditar(
                        new EntradaCobro(
                                "orden:" + orden.id(),
                                orden.obligacionId(),
                                monto,
                                Dinero.cero(Moneda.valueOf(orden.moneda())),
                                "QR_INTEROPERABLE",
                                orden.referenciaUnica(),
                                Optional.ofNullable(orden.proveedorId()),
                                true),
                        ctx)
                .pagoId();
    }

    /** Destinos de un pago tardio que {@code nucleo-financiero} sabe asentar por QR (se SUMAN al vocabulario de {@code tipo}). */
    public static final String TIPO_RECUPERACION_FONDO = "RECUPERACION_FONDO";

    public static final String TIPO_A_FAVOR = "A_FAVOR_DEL_PARTICIPANTE";

    private static boolean admiteCobro(String estado) {
        return !("PAGADO".equals(estado) || "ANULADO".equals(estado) || "CUBIERTO_POR_GARANTIA".equals(estado));
    }

    private static EventoDominio aviso(
            Orden orden, ObligacionRepositorio.Obligacion ob, Dinero monto, String tipo, ContextoSesion ctx) {
        Map<String, Object> carga = new LinkedHashMap<>();
        // Derivado de la orden y del destino: el mismo webhook reintentado produce el mismo pagoId (clave del libro).
        carga.put(
                "pagoId",
                UUID.nameUUIDFromBytes(("orden:" + orden.id() + ":" + tipo).getBytes(StandardCharsets.UTF_8))
                        .toString());
        carga.put("grupoId", ob.grupoId().toString());
        carga.put("participanteId", ob.participanteId().toString());
        carga.put("monto", monto.toString());
        carga.put("estado", ob.estado());
        carga.put("obligacionId", ob.id().toString());
        carga.put("moneda", monto.moneda().name());
        carga.put("canal", "QR_INTEROPERABLE");
        carga.put("usuarioId", ctx.usuarioId().toString());
        carga.put("tipo", tipo);
        return new EventoDominio(
                AvisoDeAporteCobrado.TIPO,
                "obligacion_aporte",
                ob.id(),
                Map.copyOf(carga),
                UUID.fromString(ctx.traza().id()));
    }
}
