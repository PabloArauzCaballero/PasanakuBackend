package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte.EntradaCobro;
import bo.aportaya.aportes.dominio.MotivoSinAplicar;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio;
import bo.aportaya.aportes.infraestructura.OrdenCobroRepositorio.Orden;
import bo.aportaya.aportes.infraestructura.PagoSinAplicarRepositorio;
import bo.aportaya.aportes.infraestructura.PagoSinAplicarRepositorio.PagoSinAplicar;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * La plata que la pasarela confirmo y no se pudo acreditar (R-BIL-41, CU-173). Entro de verdad: antes el aviso se descartaba y
 * ningun registro decia que estaba en el banco. Corre en la transaccion de quien llama.
 */
@Component
public class PagosSinAplicar {

    private static final Logger BITACORA = LoggerFactory.getLogger(PagosSinAplicar.class);
    private static final int REFERENCIA_MAXIMA = 120;

    private final PagoSinAplicarRepositorio pagos;
    private final OrdenCobroRepositorio ordenes;
    private final AcreditacionDeOrdenDeCobro acreditacion;
    private final CU21CobrarAporte cobro;
    private final EventosDelPagoSinAplicar eventos;

    public PagosSinAplicar(
            PagoSinAplicarRepositorio pagos,
            OrdenCobroRepositorio ordenes,
            AcreditacionDeOrdenDeCobro acreditacion,
            CU21CobrarAporte cobro,
            Outbox outbox) {
        this.pagos = pagos;
        this.ordenes = ordenes;
        this.acreditacion = acreditacion;
        this.cobro = cobro;
        this.eventos = new EventosDelPagoSinAplicar(outbox);
    }

    /** Una fila por aviso: el aviso repetido no llega hasta aca, y {@code webhook_id} es unico. */
    public UUID registrar(
            DSLContext dsl,
            UUID webhookId,
            UUID proveedorId,
            Optional<Orden> orden,
            String referencia,
            Optional<Dinero> importe,
            MotivoSinAplicar motivo,
            OffsetDateTime ahora,
            UUID traza) {
        Optional<Dinero> monto = importe.filter(m -> !m.esCero() && !m.esNegativo());
        var pago = new PagoSinAplicar(
                UUID.randomUUID(),
                proveedorId,
                orden.map(Orden::id),
                orden.map(Orden::obligacionId),
                orden.map(Orden::usuarioPagadorId),
                Optional.ofNullable(referencia).map(r -> r.substring(0, Math.min(r.length(), REFERENCIA_MAXIMA))),
                monto,
                monto.isEmpty() ? MotivoSinAplicar.IMPORTE_ILEGIBLE : motivo,
                PagoSinAplicarRepositorio.PENDIENTE,
                ahora,
                Optional.empty());
        pagos.insertar(dsl, webhookId, pago);
        eventos.registrado(dsl, pago, traza);
        BITACORA.warn("CU-173 · pago confirmado sin aplicar: id={}, motivo={}", pago.id(), pago.motivo());
        return pago.id();
    }

    /**
     * Lo acredita a su cuota. {@code pago} viene bloqueado y PENDIENTE. Vacio: aplicado; si no, por que no se pudo.
     *
     * @param aunqueElImporteSeaOtro lo decidieron dos personas: lo que entro se acredita tal cual, sin linea de comision
     */
    Optional<MotivoSinAplicar> aplicar(
            DSLContext dsl, PagoSinAplicar pago, boolean aunqueElImporteSeaOtro, OffsetDateTime ahora, UUID traza) {
        var orden = pago.ordenId().flatMap(id -> ordenes.porId(dsl, id));
        if (orden.isEmpty()) {
            return Optional.of(MotivoSinAplicar.ORDEN_INEXISTENTE);
        }
        var r = acreditacion.aplicar(dsl, orden.get(), pago.monto(), ahora);
        UUID pagoId = r.pagoId();
        if (!r.aplicada()) {
            boolean otroImporte =
                    r.motivo() == MotivoSinAplicar.IMPORTE_DISTINTO || r.motivo() == MotivoSinAplicar.ORDEN_YA_PAGADA;
            if (!aunqueElImporteSeaOtro
                    || !otroImporte
                    || pago.usuarioId().isEmpty()
                    || pago.monto().isEmpty()) {
                return Optional.of(r.motivo());
            }
            pagoId = cobro.acreditar(
                            new EntradaCobro(
                                    "sin-aplicar:" + pago.id(),
                                    orden.get().obligacionId(),
                                    pago.monto().get(),
                                    Dinero.cero(pago.monto().get().moneda()),
                                    "QR_INTEROPERABLE",
                                    // La referencia de la orden ya puede ser la de otro pago: es unica por proveedor.
                                    "SA-" + pago.id(),
                                    Optional.of(pago.proveedorId()),
                                    true),
                            ContextoSesion.de(pago.usuarioId().get(), "PARTICIPANTE", new Traza(traza.toString())))
                    .pagoId();
        }
        if (!pagos.cerrar(dsl, pago.id(), PagoSinAplicarRepositorio.APLICADO, pagoId, ahora)) {
            throw new IllegalStateException("CU-173 · el pago " + pago.id() + " cambio bajo el candado");
        }
        eventos.aplicado(dsl, pago, ahora, traza);
        BITACORA.info("CU-173 · pago aplicado a su cuota: id={}, pago={}", pago.id(), pagoId);
        return Optional.empty();
    }

    void anular(DSLContext dsl, PagoSinAplicar pago, OffsetDateTime ahora, UUID traza) {
        if (!pagos.cerrar(dsl, pago.id(), PagoSinAplicarRepositorio.ANULADO, null, ahora)) {
            throw new IllegalStateException("CU-173 · el pago " + pago.id() + " cambio bajo el candado");
        }
        eventos.anulado(dsl, pago, traza);
    }
}
