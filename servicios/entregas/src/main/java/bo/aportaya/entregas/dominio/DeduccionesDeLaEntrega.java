package bo.aportaya.entregas.dominio;

import bo.aportaya.entregas.dominio.puertos.DeudaCubiertaPorElFondo.Linea;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.ArrayList;
import java.util.List;

/**
 * D23 · cuanto se descuenta de la bolsa por la deuda propia cubierta por el fondo.
 *
 * <p>Una linea por deuda y <b>nunca mas que la bolsa</b>: las deudas se toman en orden y la ultima se recorta al
 * remanente, asi la suma de deducciones jamas supera la bolsa bruta (la base lo sostiene con
 * {@code ck_entrega_neto_no_negativo}; aca no se llega a intentarlo). Lo que no entra en la bolsa queda como deuda
 * viva en {@code garantia} y se descuenta de la proxima entrega: el dinero no se pierde, se difiere.
 */
public final class DeduccionesDeLaEntrega {

    private DeduccionesDeLaEntrega() {}

    public static List<Linea> acotar(Dinero bolsa, List<Linea> deudas) {
        Dinero resto = bolsa;
        List<Linea> descuentos = new ArrayList<>();
        for (Linea deuda : deudas) {
            if (!deuda.monto().moneda().equals(bolsa.moneda())) {
                throw new ErrorDeDominio("Una deuda en otra moneda no se descuenta de la bolsa (regla 91.1.2).");
            }
            if (deuda.monto().esNegativo()) {
                throw new ErrorDeDominio("Una deuda cubierta no puede ser negativa (regla 91.2.2).");
            }
            if (deuda.monto().esCero() || resto.esCero()) {
                continue;
            }
            Dinero descuento = deuda.monto().esMayorQue(resto) ? resto : deuda.monto();
            descuentos.add(new Linea(deuda.coberturaId(), descuento));
            resto = resto.menos(descuento);
        }
        return List.copyOf(descuentos);
    }
}
