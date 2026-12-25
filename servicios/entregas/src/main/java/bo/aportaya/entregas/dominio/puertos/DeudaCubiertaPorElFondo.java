package bo.aportaya.entregas.dominio.puertos;

import bo.aportaya.plataforma.dominio.Dinero;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * D23 · la deuda PROPIA del beneficiario que el fondo de garantia cubrio, es decir, lo que la entrega le descuenta para
 * que vuelva al fondo.
 *
 * <p>Es la unica deduccion que admite una entrega (decision de Pablo): ni comisiones, ni recargos ajenos, ni la deuda de
 * otro. Lo afirma el dueno del dato ({@code garantia}), preguntado FUERA de la transaccion (invariante 6). Vacio
 * significa que {@code garantia} no respondio: quien pregunta no avanza, porque entregar el pozo entero a quien debe al
 * fondo es perder plata de los demas. Una lista vacia es una respuesta: no debe nada.
 */
public interface DeudaCubiertaPorElFondo {

    /** Una deuda cubierta: el importe vivo y la cobertura que la origino (referencia, no dato personal). */
    record Linea(UUID coberturaId, Dinero monto) {}

    /** Las deudas VIVAS del cupo beneficiario, en el orden en que se descuentan (la mas antigua primero). */
    Optional<List<Linea>> delCupo(UUID cupoId);
}
