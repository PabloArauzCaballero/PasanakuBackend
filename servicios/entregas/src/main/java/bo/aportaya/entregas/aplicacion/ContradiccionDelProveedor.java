package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso.Respuesta;
import bo.aportaya.entregas.dominio.puertos.CancelacionDeDesembolso.Resultado;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.entregas.infraestructura.DevolucionRepositorio;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import java.time.OffsetDateTime;
import org.jooq.DSLContext;

/**
 * R10-40 · el proveedor confirma la CANCELACION de una orden cuyo PAGO ya habia confirmado: se contradice. Nada se mueve
 * (la orden sigue como quedo); se abre una incidencia CRITICA, una por referencia de cancelacion, para que una persona
 * concilie si el beneficiario recibio la plata.
 */
final class ContradiccionDelProveedor {

    private static final org.slf4j.Logger BITACORA = org.slf4j.LoggerFactory.getLogger(ContradiccionDelProveedor.class);

    private ContradiccionDelProveedor() {}

    static void anotar(
            DSLContext dsl,
            RetencionDeOrdenRepositorio retenciones,
            Orden orden,
            Respuesta respuesta,
            int slaHoras,
            OffsetDateTime ahora) {
        if (respuesta.resultado() != Resultado.CONFIRMADA
                || respuesta.referencia() == null
                || new DevolucionRepositorio()
                        .pagoAnotado(
                                dsl,
                                orden.id(),
                                RetencionDeOrdenRepositorio.TIPO_CONTRADICCION,
                                respuesta.referencia(),
                                false)) {
            return;
        }
        retenciones.abrirIncidencia(
                dsl,
                orden.entregaId(),
                orden.id(),
                respuesta.referencia(),
                RetencionDeOrdenRepositorio.TIPO_CONTRADICCION,
                "CRITICA",
                "R10-40: el proveedor confirmo la cancelacion de la orden " + orden.id() + " despues de confirmar su"
                        + " pago (orden " + orden.estado() + "): conciliar con el proveedor si el beneficiario recibio"
                        + " la plata.",
                slaHoras,
                ahora);
        BITACORA.warn("CU-28 · R10-40 el proveedor se contradice: orden={}", orden.id());
    }
}
