package bo.aportaya.inversiones.aplicacion;

import bo.aportaya.inversiones.dominio.Condiciones;
import bo.aportaya.inversiones.dominio.TipoProducto;
import bo.aportaya.inversiones.infraestructura.OrdenRepositorio.Orden;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Lo que el aliado confirma tiene que coincidir con lo pedido; nunca se acepta algo «porque vino firmado». */
final class ConfirmacionDeSuscripcion {

    private ConfirmacionDeSuscripcion() {}

    /**
     * Lo que el aliado confirma tiene que coincidir con lo que se pidio, y las cuotas con una cuenta propia. Vale igual
     * para lo que contesta y para lo que Tesoreria copia de su comprobante.
     */
    static void exigirQueCoincida(Orden o, Suscripcion s, Condiciones c) {
        boolean ok = s.monto() != null
                && s.monto().compareTo(o.monto()) == 0
                && s.posicionExterna() != null
                && s.transaccion() != null;
        if (ok && c.tipo() == TipoProducto.FONDO) {
            BigDecimal valor = s.valorCuota().orElse(BigDecimal.ZERO);
            ok = valor.signum() > 0
                    && s.cuotas().isPresent()
                    && o.monto()
                                    .divide(valor, 6, RoundingMode.DOWN)
                                    .compareTo(s.cuotas().get())
                            == 0;
        }
        if (ok && c.tipo() == TipoProducto.DPF) {
            ok = s.vencimiento().filter(v -> v.isAfter(s.constitucion())).isPresent();
        }
        if (!ok) {
            throw Errores.de(
                    122, 2, "La confirmacion del aliado no coincide con la orden: no se registra la posicion.");
        }
    }
}
