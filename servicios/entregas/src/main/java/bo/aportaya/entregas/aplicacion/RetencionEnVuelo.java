package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaIntento;
import bo.aportaya.entregas.dominio.ReintentoDeDesembolso;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import org.jooq.DSLContext;

/**
 * R10-18 · la respuesta del proveedor sobre una orden cuya cuenta destino dejo de estar apta mientras estaba en vuelo.
 *
 * <p>Antes, {@code anotarRespuesta} acreditaba sin volver a mirar la cuenta: el control de R-DES-02 vivia solo en el
 * INSERT de la orden. Ahora, antes de acreditar o de programar un reintento, se pregunta otra vez (la misma funcion
 * que usa el trigger). Si la cuenta ya no esta apta, la orden queda RETENIDA: ni ACREDITADA ni reintentada, la entrega
 * no se da por entregada, y no sale {@code entregas.desembolso_acreditado}, que es el que lleva el asiento a nucleo
 * (no hay asiento que revertir: nunca se emitio). Una persona la resuelve por la incidencia: la anula con cuatro ojos
 * ({@link CU28AnularOrden}) o, si el proveedor informo que pago, gestiona el recupero (no se anula: habilitaria un
 * segundo pago).
 */
final class RetencionEnVuelo {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(RetencionEnVuelo.class);
    static final List<String> VIVAS = List.of("CREADA", "ENVIADA_A_PROVEEDOR", "EN_PROCESO");

    /** R10-37 / R10-40 · de donde se concilia un pago confirmado tarde: la RETENIDA y la misma con la anulacion pedida. */
    static final List<String> CONCILIABLES = List.of("RETENIDA", CU28AnularOrden.PENDIENTE);

    private final DesembolsoRepositorio desembolsos;
    private final RetencionDeOrdenRepositorio retenciones;
    private final int slaHoras;

    RetencionEnVuelo(DesembolsoRepositorio desembolsos, RetencionDeOrdenRepositorio retenciones, int slaHoras) {
        this.desembolsos = desembolsos;
        this.retenciones = retenciones;
        this.slaHoras = slaHoras;
    }

    static boolean detenida(String estado) {
        // R10-23: ANULACION_PENDIENTE tampoco se mueve; un pago informado ahi impide terminar la anulacion.
        return "RETENIDA".equals(estado) || "CANCELADA".equals(estado) || "ANULACION_PENDIENTE".equals(estado);
    }

    Optional<String> motivoNoApta(DSLContext dsl, Orden orden) {
        return retenciones.motivoNoApta(dsl, orden.cuentaDestinoId(), orden.entregaId());
    }

    /** El proveedor informo el pago, pero la cuenta ya no esta apta: no se acredita, se retiene (CRITICA). */
    SalidaIntento pagoRetenido(
            DSLContext dsl, Orden orden, EntradaRespuesta entrada, String motivo, OffsetDateTime ahora) {
        int numero = cerrarIntento(dsl, orden, entrada, ahora);
        retenciones.retener(dsl, orden.id(), VIVAS, entrada.referenciaProveedor());
        abrir(
                dsl,
                orden,
                "CRITICA",
                "el proveedor informo el pago pero la cuenta destino ya no esta apta (" + motivo
                        + "). No se acredito: confirmar con el proveedor y gestionar el recupero.",
                ahora);
        BITACORA.warn("CU-28 · R10-18 pago informado retenido: orden={}, motivo={}", orden.id(), motivo);
        return new SalidaIntento(orden.id(), "RETENIDA", numero, null, true);
    }

    /** Un fallo reintentable hacia una cuenta que ya no esta apta no se reintenta: se retiene (ALTA). */
    SalidaIntento reintentoRetenido(
            DSLContext dsl, Orden orden, EntradaRespuesta entrada, String motivo, OffsetDateTime ahora) {
        int numero = cerrarIntento(dsl, orden, entrada, ahora);
        retenciones.retener(dsl, orden.id(), VIVAS, null);
        abrir(
                dsl,
                orden,
                "ALTA",
                "la cuenta destino ya no esta apta (" + motivo + "): no se reintenta. Anularla"
                        + " (cuatro ojos) y emitir otra hacia una cuenta apta.",
                ahora);
        BITACORA.warn("CU-28 · R10-18 reintento retenido: orden={}, motivo={}", orden.id(), motivo);
        return new SalidaIntento(orden.id(), "RETENIDA", numero, null, true);
    }

    /**
     * R10-33 · la orden se quedo sin siguiente intento (tope o definitivo) y ALGUNO de sus intentos quedo PENDIENTE o
     * TIMEOUT: pudo pagarse. No es RECHAZADA (eso libera la entrega y deja emitir otra orden): queda RETENIDA, viva, con
     * incidencia. Se libera solo por la anulacion de R10-23, que exige la cancelacion confirmada por el proveedor.
     */
    boolean desenlaceDesconocido(DSLContext dsl, Orden orden) {
        return retenciones.llegoAlProveedor(dsl, orden.id());
    }

    SalidaIntento agotadaSinDesenlace(DSLContext dsl, Orden orden, int numero, OffsetDateTime ahora) {
        retenciones.retener(dsl, orden.id(), VIVAS, null);
        retenciones.abrirIncidencia(
                dsl,
                orden.entregaId(),
                orden.id(),
                RetencionDeOrdenRepositorio.TIPO_DESENLACE,
                "ALTA",
                "R10-33: la orden de desembolso " + orden.id() + " se quedo sin intentos con desenlace desconocido"
                        + " (el proveedor no confirmo si pago). Sigue RETENIDA: conciliar con el proveedor; anularla"
                        + " exige su cancelacion confirmada.",
                slaHoras,
                ahora);
        BITACORA.warn("CU-28 · R10-33 sin intentos con desenlace desconocido, retenida: orden={}", orden.id());
        return new SalidaIntento(orden.id(), "RETENIDA", numero, null, true);
    }

    /**
     * R10-37 · la RETENIDA por desenlace desconocido (su incidencia la abrio {@link #agotadaSinDesenlace}) cuyo pago
     * confirma el proveedor tarde sobre una cuenta que SIGUE apta: la plata salio bien y se acredita por el camino de
     * siempre. Una retenida por cuenta no apta (R10-18) o con un monto en discusion no: la decide una persona.
     *
     * <p>R10-40 · lo mismo con la anulacion pedida ({@code ANULACION_PENDIENTE}): el operador la pidio porque no se sabia
     * si se habia pagado; el proveedor contesta que SI. Se acredita y la anulacion queda sin efecto (nunca dos pagos: la
     * entrega queda ENTREGADA y no admite otra orden).
     */
    boolean conciliable(DSLContext dsl, Orden orden, EntradaRespuesta entrada) {
        if (!entrada.exitoso() || !CONCILIABLES.contains(orden.estado()) || entrada.referenciaProveedor() == null) {
            return false;
        }
        if (!retenciones.retenidaPorDesenlace(dsl, orden.id())
                || motivoNoApta(dsl, orden).isPresent()) {
            return false;
        }
        var informado = retenciones.pagoInformado(dsl, orden.id());
        return informado.isEmpty() || informado.get().equals(entrada.referenciaProveedor());
    }

    /** Anota el intento EXITOSO, acredita por {@link AcreditacionDePago} y cierra la incidencia de desenlace. */
    SalidaIntento conciliar(
            DSLContext dsl,
            Orden orden,
            EntradaRespuesta entrada,
            OffsetDateTime ahora,
            Supplier<SalidaIntento> acreditar) {
        cerrarIntento(dsl, orden, entrada, ahora);
        var salida = acreditar.get();
        String resolucion = "R10-37: el proveedor confirmo el pago (referencia " + entrada.referenciaProveedor()
                + "); la orden quedo ACREDITADA."
                + (CU28AnularOrden.PENDIENTE.equals(orden.estado())
                        ? " R10-40: la anulacion pedida queda sin efecto (la plata salio)."
                        : "");
        retenciones.resolverIncidenciaDeDesenlace(dsl, orden.id(), resolucion, ahora);
        // R10-42: la incidencia de «recupero» de ESTA orden ya no tiene objeto (la cuenta volvio a estar apta).
        retenciones.resolverIncidenciasDeCuentaDeOrden(dsl, orden.id(), resolucion, ahora);
        BITACORA.info("CU-28 · R10-37 pago tardio conciliado: orden={}, desde={}", orden.id(), orden.estado());
        return salida;
    }

    /** R10-37 · el proveedor informa haber pagado un monto distinto del de la orden (viva, retenida o en anulacion). */
    boolean montoDistinto(Orden orden, EntradaRespuesta entrada) {
        return entrada.exitoso()
                && entrada.montoAcreditado() != null
                && (VIVAS.contains(orden.estado()) || CONCILIABLES.contains(orden.estado()))
                && !entrada.montoAcreditado().equals(orden.monto());
    }

    /** No se acredita: la orden queda RETENIDA con el pago anotado e incidencia CRITICA (una por referencia). */
    SalidaIntento pagoDiscrepante(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        String referencia = entrada.referenciaProveedor();
        if (retenciones.hayIncidenciaDeReferencia(
                dsl, orden.id(), RetencionDeOrdenRepositorio.TIPO_MONTO, referencia)) {
            return new SalidaIntento(orden.id(), "RETENIDA", desembolsos.intentosDe(dsl, orden.id()), null, false);
        }
        int numero = cerrarIntento(dsl, orden, entrada, ahora);
        // R10-40: con la anulacion pedida, el pago informado la deja sin objeto: vuelve a RETENIDA sin datos de
        // anulacion.
        retenciones.volverARetenida(dsl, orden.id());
        retenciones.retener(dsl, orden.id(), VIVAS, referencia);
        retenciones.anotarPagoInformado(dsl, orden.id(), referencia);
        retenciones.abrirIncidencia(
                dsl,
                orden.entregaId(),
                orden.id(),
                referencia,
                RetencionDeOrdenRepositorio.TIPO_MONTO,
                "CRITICA",
                "R10-37: el proveedor informo un pago de la orden de desembolso " + orden.id()
                        + " por un monto distinto del ordenado. No se acredito: conciliar con el proveedor.",
                slaHoras,
                ahora);
        BITACORA.warn("CU-28 · R10-37 pago con monto distinto, retenido: orden={}", orden.id());
        return new SalidaIntento(orden.id(), "RETENIDA", numero, null, true);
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
     * Una respuesta sobre una orden ya RETENIDA o CANCELADA nunca la mueve. El mismo pago informado otra vez es un
     * reintento del proveedor (no duplica nada); un pago informado por primera vez sobre una detenida es plata que
     * salio sin poder acreditarse: queda anotado y abre una incidencia CRITICA (una por referencia, con la referencia en
     * la evidencia: R10-43 la usa para frenar la orden siguiente).
     *
     * <p>R10-40 · sobre {@code ANULACION_PENDIENTE} (aca solo llega si no se pudo conciliar: cuenta no apta o monto en
     * discusion) la anulacion pierde objeto en el mismo paso: vuelve a RETENIDA, sin datos de anulacion. R10-42 · solo se
     * habla de «recupero» cuando la cuenta ya no esta apta; con la cuenta apta, se concilia con el proveedor.
     */
    SalidaIntento sobreDetenida(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        var informado = retenciones.pagoInformado(dsl, orden.id());
        String referencia = entrada.referenciaProveedor();
        if (!entrada.exitoso()
                || (informado.isPresent() && informado.get().equals(referencia))
                || (referencia != null
                        && retenciones.hayIncidenciaDeReferencia(
                                dsl, orden.id(), RetencionDeOrdenRepositorio.TIPO_CUENTA, referencia))) {
            if (!entrada.exitoso()) {
                cerrarIntento(dsl, orden, entrada, ahora);
            }
            return new SalidaIntento(orden.id(), orden.estado(), desembolsos.intentosDe(dsl, orden.id()), null, false);
        }
        int numero = cerrarIntento(dsl, orden, entrada, ahora);
        String estado = orden.estado();
        if (CU28AnularOrden.PENDIENTE.equals(estado)) {
            retenciones.volverARetenida(dsl, orden.id());
            estado = "RETENIDA";
        }
        retenciones.anotarPagoInformado(dsl, orden.id(), referencia);
        var noApta = motivoNoApta(dsl, orden);
        String que = "el proveedor informo un pago sobre una orden " + orden.estado() + ". No se acredito: "
                + (noApta.isPresent()
                        ? "la cuenta destino ya no esta apta (" + noApta.get()
                                + "); confirmar con el proveedor y gestionar el recupero."
                        : "conciliar con el proveedor.");
        retenciones.abrirIncidencia(
                dsl,
                orden.entregaId(),
                orden.id(),
                referencia,
                RetencionDeOrdenRepositorio.TIPO_CUENTA,
                "CRITICA",
                "R10-18: la orden de desembolso " + orden.id() + " quedo detenida: " + que,
                slaHoras,
                ahora);
        BITACORA.warn("CU-28 · R10-18 pago informado sobre orden detenida: orden={}, estado={}", orden.id(), estado);
        return new SalidaIntento(orden.id(), estado, numero, null, true);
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
        int numero = cerrarIntento(dsl, orden, entrada, ahora);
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

    private int cerrarIntento(DSLContext dsl, Orden orden, EntradaRespuesta entrada, OffsetDateTime ahora) {
        // R10-23: un TIMEOUT es desenlace desconocido (la orden pudo pagarse), no un fallo.
        String resultado =
                entrada.exitoso() ? "EXITOSO" : ReintentoDeDesembolso.resultadoDelFallo(entrada.codigoError());
        String codigo = entrada.exitoso() ? null : entrada.codigoError();
        return desembolsos
                .cerrarIntentoPendiente(dsl, orden.id(), ahora, resultado, codigo, entrada.mensajeProveedor(), null)
                .orElseGet(() -> {
                    int numero = desembolsos.intentosDe(dsl, orden.id()) + 1;
                    desembolsos.registrarIntento(
                            dsl,
                            orden.id(),
                            numero,
                            entrada.iniciado(),
                            ahora,
                            resultado,
                            codigo,
                            entrada.mensajeProveedor(),
                            null);
                    return numero;
                });
    }

    private void abrir(DSLContext dsl, Orden orden, String severidad, String que, OffsetDateTime ahora) {
        retenciones.abrirIncidencia(
                dsl,
                orden.entregaId(),
                orden.id(),
                severidad,
                "R10-18: la orden de desembolso " + orden.id() + " quedo detenida: " + que,
                slaHoras,
                ahora);
    }
}
