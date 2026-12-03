package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import java.time.OffsetDateTime;
import org.jooq.DSLContext;

/**
 * CU-28 · un pago informado por el proveedor sobre una orden que ya CERRO su camino (ACREDITADA o RECHAZADA): nunca se
 * acredita otra vez, pero la noticia de esa plata no se pierde. Separado de {@link RetencionEnVuelo} (H19, barrido de
 * la maquina de estados de REV-10 9.ª pasada).
 */
final class PagoSobreOrdenCerrada {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(PagoSobreOrdenCerrada.class);

    private final RetencionDeOrdenRepositorio retenciones;
    private final RetencionEnVuelo retencion;
    private final int slaHoras;

    PagoSobreOrdenCerrada(RetencionDeOrdenRepositorio retenciones, RetencionEnVuelo retencion, int slaHoras) {
        this.retenciones = retenciones;
        this.retencion = retencion;
        this.slaHoras = slaHoras;
    }

    /** R10-37 · otro pago (otra referencia) sobre una orden ya ACREDITADA: nada se mueve, incidencia CRITICA. */
    void otraReferencia(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        String referencia = entrada.referenciaProveedor();
        if (!entrada.exitoso() || !"ACREDITADA".equals(orden.estado()) || referencia == null) {
            return;
        }
        var acreditada = retenciones.pagoInformado(dsl, orden.id());
        if (acreditada.isEmpty()
                || acreditada.get().equals(referencia)
                || retenciones.hayIncidenciaDeReferencia(
                        dsl, orden.id(), RetencionDeOrdenRepositorio.TIPO_DUPLICADO, referencia)) {
            return;
        }
        retenciones.abrirIncidencia(
                dsl,
                orden.entregaId(),
                orden.id(),
                referencia,
                RetencionDeOrdenRepositorio.TIPO_DUPLICADO,
                "CRITICA",
                "R10-37: el proveedor informo otro pago sobre la orden de desembolso " + orden.id()
                        + ", ya acreditada con otra referencia: posible doble pago. Conciliar con el proveedor.",
                slaHoras,
                ahora);
        BITACORA.warn("CU-28 · R10-37 otro pago sobre orden acreditada: orden={}", orden.id());
    }

    /**
     * H19 (barrido) · el proveedor informa que pago una orden RECHAZADA (le habia contestado un fallo definitivo). Antes
     * se ignoraba en silencio: la entrega ya se habia liberado y la noticia de esa plata se perdia. No se acredita (puede
     * haber otra orden para la misma entrega): queda la referencia anotada y una incidencia CRITICA de posible doble pago,
     * una por referencia; R10-43 frena la orden siguiente mientras siga abierta.
     */
    SalidaIntento sobreRechazada(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        String referencia = entrada.referenciaProveedor();
        if (!entrada.exitoso()
                || referencia == null
                || retenciones.hayIncidenciaDeReferencia(
                        dsl, orden.id(), RetencionDeOrdenRepositorio.TIPO_DUPLICADO, referencia)) {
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
}
