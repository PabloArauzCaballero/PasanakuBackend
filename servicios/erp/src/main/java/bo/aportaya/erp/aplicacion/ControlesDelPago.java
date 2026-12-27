package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.dominio.ImporteDeCompra;
import bo.aportaya.erp.infraestructura.ComprasRepositorio;
import bo.aportaya.erp.infraestructura.FacturaBloqueada;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.jooq.DSLContext;

/** CU-103 · Lo que un pago tiene que cumplir contra su factura, ya bloqueada. La base los repite: aca se explican, alla se cumplen. */
final class ControlesDelPago {

    private static final DateTimeFormatter DIA_Y_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private ControlesDelPago() {}

    /** AP-CU103-11 · R-CTB-05 y 15: sin saber quien cargo, pidio o dio de alta, no se aprueba ni se paga. */
    static void exigirQueConsten(FacturaBloqueada.Personas personas) {
        if (!personas.constan()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 11),
                    "No consta quien cargo la factura, pidio la compra o dio de alta al proveedor: antes lo tiene que"
                            + " reconfirmar otra persona.");
        }
    }

    /** Responde a que pago anulado reemplaza este, o {@code null} si es uno nuevo (R-CTB-57). */
    static UUID comprobar(
            ComprasRepositorio compras,
            DSLContext dsl,
            FacturaBloqueada factura,
            EntradaPago entrada,
            UUID autorizadoPor) {
        if (factura.conAnulacion()) {
            throw RechazoDeAnulacion.ANULADO.error();
        }
        // AP-CU103-02 · R-CTB-05. Se comprueba aca para poder explicarlo; la base lo
        // frena igual con fn_ctb_segregacion_pago.
        if (factura.personas().aprobo() == null) {
            throw new ErrorDeNegocio(CodigoError.de(103, 2), "La factura no esta aprobada: no se puede pagar.");
        }
        if (factura.personas().aprobo().equals(autorizadoPor)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 2), "Quien aprobo la factura no puede ademas autorizar su pago (R-CTB-05).");
        }

        // AP-CU103-14 · R-CTB-55.
        if (factura.esperaSegunda()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 14),
                    "Por su importe la factura espera una segunda aprobacion: todavia no se paga.");
        }
        if (autorizadoPor.equals(factura.personas().dioLaSegunda())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 2),
                    "Quien dio la segunda aprobacion no puede ademas autorizar el pago (R-CTB-55).");
        }

        exigirQueConsten(factura.personas());
        if (autorizadoPor.equals(factura.personas().cargo())
                || autorizadoPor.equals(factura.personas().dioDeAltaAlProveedor())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 2),
                    "Quien cargo la factura o dio de alta al proveedor no puede ademas autorizar su pago (R-CTB-05).");
        }

        if (compras.intervinoEnLaCuenta(dsl, entrada.facturaId(), autorizadoPor)) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 2),
                    "Quien propuso o confirmo la cuenta del proveedor no puede ademas autorizar su pago (R-CTB-60).");
        }

        // AP-CU103-07 · R-CTB-12: el saldo solo tiene sentido en la moneda de la factura.
        if (!factura.moneda().equals(entrada.moneda())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 7),
                    "La factura es en %s: no se paga en %s.".formatted(factura.moneda(), entrada.moneda()));
        }

        // AP-CU103-10: un pago de cero no paga nada, y uno con tres decimales no existe. La moneda ya es la de la
        // factura:
        // que hoy se cargue solo en bolivianos no impide pagar una de antes en la suya.
        ImporteDeCompra.motivoPorElImporte(entrada.monto()).ifPresent(motivo -> {
            throw new ErrorDeNegocio(CodigoError.de(103, 10), motivo);
        });

        BigDecimal pagadoNuevo = factura.montoPagado().add(entrada.monto());
        // AP-CU103-08 · R-CTB-04: el saldo nunca queda negativo.
        if (pagadoNuevo.compareTo(factura.monto()) > 0) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 4),
                    "El pago (%s) excede el saldo pendiente (%s)."
                            .formatted(
                                    entrada.monto().toPlainString(),
                                    factura.monto()
                                            .subtract(factura.montoPagado())
                                            .toPlainString()));
        }

        // AP-CU103-09 · R-CTB-16.
        if ("EFECTIVO".equals(entrada.formaPago())) {
            throw new ErrorDeNegocio(CodigoError.de(103, 9), "A un proveedor no se le paga en efectivo.");
        }
        String comprobante = entrada.numeroComprobante();
        if (comprobante == null || comprobante.chars().noneMatch(Character::isLetterOrDigit)) {
            throw new ErrorDeNegocio(CodigoError.de(103, 9), "Falta el numero de la transferencia o del cheque.");
        }
        UUID reemplazaA = aCualReemplaza(compras, dsl, entrada);
        // AP-CU103-17 · R-CTB-60. Lo que se vuelve a cargar no espera hasta el importe que ya salio antes del cambio.
        compras.esperaDeLaCuenta(dsl, entrada.facturaId(), entrada.monto(), reemplazaA)
                .ifPresent(hasta -> {
                    throw new ErrorDeNegocio(
                            CodigoError.de(103, 17),
                            "La cuenta del proveedor cambio: no se le paga hasta el %s, hora de La Paz."
                                    .formatted(DIA_Y_HORA.format(hasta.atZoneSameInstant(Reloj.ZONA))));
                });
        if (compras.comprobanteUsado(dsl, entrada.formaPago(), comprobante, reemplazaA)) {
            throw new ErrorDeNegocio(CodigoError.de(103, 9), "Ese comprobante ya respalda otro pago.");
        }
        return reemplazaA;
    }

    /**
     * AP-CU103-16 · R-CTB-57. El dinero de un pago cargado con un dato equivocado salio: mientras no se lo vuelva a cargar, la
     * factura parece impaga. Quien paga lo dice expresamente: ligarlos en silencio tomaria un pago nuevo por la correccion.
     */
    private static UUID aCualReemplaza(ComprasRepositorio compras, DSLContext dsl, EntradaPago entrada) {
        var esperado =
                compras.pagoPorReemplazar(dsl, entrada.facturaId(), entrada.formaPago(), entrada.numeroComprobante());
        if (esperado.isPresent() && !entrada.corrigeAlAnulado()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 16),
                    "Esta factura tiene un pago anulado por un dato equivocado: primero se vuelve a cargar ese.");
        }
        if (esperado.isEmpty() && entrada.corrigeAlAnulado()) {
            throw new ErrorDeNegocio(
                    CodigoError.de(103, 16), "Esta factura no tiene un pago que falte volver a cargar.");
        }
        return esperado.orElse(null);
    }
}
