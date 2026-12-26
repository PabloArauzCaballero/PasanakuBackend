package bo.aportaya.tarifas.aplicacion;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.dominio.MaximoDevolvible;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.DevolucionRepositorio;
import java.util.Map;
import java.util.UUID;

/**
 * Las comprobaciones y las respuestas de reintento de CU-33, aparte de la transaccion: lo que dice «no» (tope, factura)
 * y lo que contesta cuando el mismo pedido llega otra vez. No abre transaccion ni escribe: lo llama
 * {@link CU33DevolverComision} dentro de la suya.
 */
final class ReglasDeDevolucion {

    private final DevengoRepositorio devengos;
    private final DevolucionRepositorio devoluciones;

    ReglasDeDevolucion(DevengoRepositorio devengos, DevolucionRepositorio devoluciones) {
        this.devengos = devengos;
        this.devoluciones = devoluciones;
    }

    static ErrorDeNegocio excede(Dinero cobrado, MaximoDevolvible maximo) {
        return new ErrorDeNegocio(
                CodigoError.de(33, 1),
                "La devolucion excede lo cobrado: quedan " + maximo.disponible() + ".",
                Map.of(
                        "cobrado", cobrado.toString(),
                        "yaDevuelto", maximo.yaDevuelto().toString()));
    }

    /** AP-CU33-06 · R-TAR-24: quien pago la comision recibe la devolucion; no la pide ni la autoriza. */
    void exigirAjena(org.jooq.DSLContext dsl, UUID devengoId, UUID persona) {
        var devengo = devengos.ver(dsl, devengoId)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(33, 2), "Ese devengo no existe."));
        if (devengo.usuarioObligadoId().equals(persona)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(33, 6), "Esa comision la pagaste vos: su devolucion la deciden otras personas.");
        }
    }

    /**
     * REV1-R2-01 · R-TAR-10: la plata y el papel van atados. Sin factura no hay nota que emitir, y devolver sin ella
     * deja un ingreso declarado que ya no existe: no se devuelve (ambiguedad A5 del PLAN). Una factura emitida offline y
     * sin enviar no admite nota de credito todavia (AP-CU33-03): primero se envia el original.
     */
    DevolucionRepositorio.Factura exigirFacturaEnviada(org.jooq.DSLContext dsl, UUID devengoId) {
        var factura = devoluciones.facturaDe(dsl, devengoId);
        if (factura.isEmpty()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(33, 3),
                    "Ese devengo no tiene factura: la devolucion sale con su nota de credito o no sale.",
                    Map.of("motivo", "SIN_FACTURA"));
        }
        if ("EMITIDA_OFFLINE".equals(factura.get().estadoFiscal())
                && factura.get().loteEnvioId() == null) {
            throw new ErrorDeNegocio(
                    CodigoError.de(33, 3),
                    "La factura sigue offline sin enviar: primero se envia y despues se emite la nota.");
        }
        return factura.get();
    }

    /**
     * El reintento de la solicitud devuelve la original. Si la clave se usa para otra cosa (otro monto, otro motivo,
     * otra persona), no es un reintento: es un error del cliente, y no se crea otra solicitud.
     */
    CU33DevolverComision.SalidaSolicitud solicitudRepetida(
            org.jooq.DSLContext dsl,
            DevolucionRepositorio.Devolucion previa,
            CU33DevolverComision.EntradaSolicitud entrada,
            ContextoSesion ctx) {
        // R1-05: es reintento solo si es el MISMO pedido, campo por campo.
        boolean mismoPedido = previa.monto().equals(entrada.monto())
                && ctx.usuarioId().equals(previa.solicitadaPor())
                && previa.motivo().equals(entrada.motivo())
                && previa.detalle().equals(entrada.detalle())
                && previa.forma().equals(entrada.forma())
                && previa.reclamoId().equals(entrada.reclamoId());
        if (!mismoPedido) {
            throw new ErrorDeNegocio(
                    CodigoError.de(33, 1), "La clave de idempotencia ya identifica otra devolucion de este devengo.");
        }
        return new CU33DevolverComision.SalidaSolicitud(previa.id(), previa.estado());
    }

    /** Autorizar otra vez una ya ejecutada: la misma respuesta, con su nota y lo que queda disponible HOY. */
    CU33DevolverComision.SalidaDevolucion ejecutadaRepetida(
            org.jooq.DSLContext dsl, DevolucionRepositorio.Devolucion previa) {
        Dinero cobrado =
                devengos.cobradoDe(dsl, previa.devengoId(), previa.monto().moneda());
        Dinero disponibleAntes = cobrado.menos(devoluciones.devueltoAntesDe(dsl, previa.devengoId(), previa));
        Dinero disponibleHoy = cobrado.menos(
                devoluciones.devueltoDe(dsl, previa.devengoId(), previa.monto().moneda()));
        var nota = devoluciones.notaDe(dsl, previa.id());
        return new CU33DevolverComision.SalidaDevolucion(
                previa.id(),
                nota.map(DevolucionRepositorio.Nota::id).orElse(null),
                nota.map(DevolucionRepositorio.Nota::cuf).orElse(null),
                !disponibleAntes.esMayorQue(previa.monto()),
                disponibleHoy);
    }
}
