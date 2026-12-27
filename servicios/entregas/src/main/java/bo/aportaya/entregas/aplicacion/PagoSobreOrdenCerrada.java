package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio.Hecho;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import java.time.OffsetDateTime;
import org.jooq.DSLContext;

/**
 * CU-28 · un pago informado por el proveedor sobre una orden que ya CERRO su camino (ACREDITADA, RECHAZADA o DEVUELTA_POR_BANCO): nunca se
 * acredita otra vez, pero la noticia de esa plata no se pierde. Separado de {@link RetencionEnVuelo} (H19, barrido de
 * la maquina de estados de REV-10 9.ª pasada).
 */
final class PagoSobreOrdenCerrada {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(PagoSobreOrdenCerrada.class);

    private final RetencionDeOrdenRepositorio retenciones;
    private final RetencionEnVuelo retencion;
    private final DevolucionRepositorio devoluciones = new DevolucionRepositorio();
    private final int slaHoras;

    PagoSobreOrdenCerrada(RetencionDeOrdenRepositorio retenciones, RetencionEnVuelo retencion, int slaHoras) {
        this.retenciones = retenciones;
        this.retencion = retencion;
        this.slaHoras = slaHoras;
    }

    /** El banco la rechazo o la devolvio: ese camino no vuelve a acreditar. */
    static boolean sinCamino(Orden orden) {
        return "RECHAZADA".equals(orden.estado()) || DevolucionRepositorio.DEVUELTA.equals(orden.estado());
    }

    SalidaIntento anotar(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        return DevolucionRepositorio.DEVUELTA.equals(orden.estado())
                ? sobreDevuelta(dsl, orden, entrada, ahora)
                : sobreRechazada(dsl, orden, entrada, ahora);
    }

    /** R10-37 · otro pago (otra referencia) sobre una orden ya ACREDITADA: nada se mueve, incidencia CRITICA. */
    void otraReferencia(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        String referencia = entrada.referenciaProveedor();
        if (!entrada.exitoso() || !"ACREDITADA".equals(orden.estado()) || referencia == null) {
            return;
        }
        var acreditada = retenciones.pagoInformado(dsl, orden.id());
        boolean otroImporte = deOtroImporte(orden, entrada);
        boolean elMismo = acreditada.isPresent() && acreditada.get().equals(referencia);
        // El mismo pago dicho ahora por otro importe se contradice: tambien queda para conciliar.
        if (acreditada.isEmpty() || (elMismo && !otroImporte) || anotado(dsl, orden, referencia, otroImporte)) {
            return;
        }
        if (!elMismo && !anotado(dsl, orden, referencia, !otroImporte)) {
            retencion.aclararConOtroPago(dsl, orden, entrada, ahora);
        }
        var incidencia = retenciones.abrirIncidencia(
                dsl,
                orden.entregaId(),
                orden.id(),
                referencia,
                tipoDeIncidencia(dsl, orden, referencia, otroImporte),
                "CRITICA",
                "R10-37: el proveedor informo otro pago sobre la orden de desembolso " + orden.id()
                        + (elMismo
                                ? ", ya acreditada, con la misma referencia y otro importe. Conciliar con el proveedor."
                                : ", ya acreditada con otra referencia: posible doble pago. Conciliar con el proveedor."),
                slaHoras,
                ahora);
        if (otroImporte) {
            devoluciones.decirQueFue(dsl, incidencia, Hecho.PAGO_DE_OTRO_IMPORTE);
        }
        BITACORA.warn("CU-28 · R10-37 otro pago sobre orden acreditada: orden={}", orden.id());
    }

    /**
     * El proveedor informa el pago de una orden que el banco YA devolvio. Si es la primera noticia de ese pago, es la confirmacion
     * que venia atras de la devolucion: se anota y nada se mueve. Si trae otra referencia u otro importe, puede ser un segundo
     * pago: incidencia CRITICA, y mientras siga abierta no se emite otra orden (R10-43). Si el banco ya habia devuelto tambien ese,
     * queda resuelta en el acto.
     */
    private SalidaIntento sobreDevuelta(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        var nada = new SalidaIntento(null, orden.estado(), 0, null, false);
        String referencia = entrada.referenciaProveedor();
        if (!entrada.exitoso() || referencia == null) {
            return nada;
        }
        var conocida = retenciones.pagoInformado(dsl, orden.id());
        boolean otroImporte = deOtroImporte(orden, entrada);
        retenciones.anotarPagoInformado(dsl, orden.id(), referencia);
        if (!otroImporte && (conocida.isEmpty() || conocida.get().equals(referencia))) {
            return nada;
        }
        if (!anotado(dsl, orden, referencia, otroImporte)) {
            var incidencia = retenciones.abrirIncidencia(
                    dsl,
                    orden.entregaId(),
                    orden.id(),
                    referencia,
                    tipoDeIncidencia(dsl, orden, referencia, otroImporte),
                    "CRITICA",
                    "El proveedor informo otro pago de la orden de desembolso " + orden.id()
                            + ", que el banco ya habia devuelto: posible doble pago. Conciliar con el proveedor antes de"
                            + " pagar de nuevo.",
                    slaHoras,
                    ahora);
            if (otroImporte) {
                devoluciones.decirQueFue(dsl, incidencia, Hecho.PAGO_DE_OTRO_IMPORTE);
            } else if (devoluciones.pagosSinDevolver(dsl, orden.id(), null) <= 0) {
                devoluciones.resolverIncidencias(
                        dsl, orden.id(), "Cada pago de la orden tiene su devolucion: este ya habia vuelto.", ahora);
            }
            BITACORA.warn("CU-28 · otro pago sobre orden devuelta: orden={}", orden.id());
        }
        return nada;
    }

    /**
     * H19 (barrido) · el proveedor informa que pago una orden RECHAZADA (le habia contestado un fallo definitivo). Antes
     * se ignoraba en silencio: la entrega ya se habia liberado y la noticia de esa plata se perdia. No se acredita (puede
     * haber otra orden para la misma entrega): queda la referencia anotada y una incidencia CRITICA de posible doble pago,
     * una por referencia; R10-43 frena la orden siguiente mientras siga abierta.
     */
    private SalidaIntento sobreRechazada(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        String referencia = entrada.referenciaProveedor();
        if (!entrada.exitoso() || referencia == null || anotado(dsl, orden, referencia, false)) {
            return new SalidaIntento(null, orden.estado(), 0, null, false);
        }
        int numero = retencion.cerrarIntento(dsl, orden, entrada, ahora);
        retenciones.anotarPagoInformado(dsl, orden.id(), referencia);
        retenciones.abrirIncidencia(
                dsl,
                orden.entregaId(),
                orden.id(),
                referencia,
                RetencionDeOrdenRepositorio.TIPO_DUPLICADO,
                "CRITICA",
                "H19: el proveedor informo el pago de la orden de desembolso " + orden.id()
                        + ", que habia rechazado: posible doble pago. No se acredito: conciliar con el proveedor.",
                slaHoras,
                ahora);
        BITACORA.warn("CU-28 · H19 pago informado sobre orden rechazada: orden={}", orden.id());
        return new SalidaIntento(orden.id(), orden.estado(), numero, null, true);
    }

    private boolean anotado(DSLContext dsl, Orden orden, String referencia, boolean otroImporte) {
        return devoluciones.pagoAnotado(
                        dsl, orden.id(), RetencionDeOrdenRepositorio.TIPO_DUPLICADO, referencia, otroImporte)
                || (otroImporte
                        && devoluciones.pagoAnotado(
                                dsl, orden.id(), RetencionDeOrdenRepositorio.TIPO_MONTO, referencia, true));
    }

    /** Una referencia que ya abrio su posible doble pago no abre otro: si vuelve con otro importe, lo que falta conciliar es el monto. */
    private String tipoDeIncidencia(DSLContext dsl, Orden orden, String referencia, boolean otroImporte) {
        return otroImporte && anotado(dsl, orden, referencia, false)
                ? RetencionDeOrdenRepositorio.TIPO_MONTO
                : RetencionDeOrdenRepositorio.TIPO_DUPLICADO;
    }

    private static boolean deOtroImporte(Orden orden, EntradaRespuesta entrada) {
        return entrada.montoAcreditado() != null && !entrada.montoAcreditado().equals(orden.monto());
    }
}
