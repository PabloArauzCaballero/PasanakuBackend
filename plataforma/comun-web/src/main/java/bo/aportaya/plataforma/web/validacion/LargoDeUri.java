package bo.aportaya.plataforma.web.validacion;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.constraints.Size;
import java.net.URI;

/**
 * El largo de una URI del contrato, validado en TODOS los servicios; null es valido (lo decide {@code @NotNull}).
 *
 * <p>Un {@code format: uri} con {@code maxLength} se genera como {@code @Size} sobre un {@link URI}, y Hibernate
 * Validator no trae un validador para esa pareja: respondia 500 a todo pedido, tambien al correcto. Nacio en publicidad
 * (brecha L1-B12) y vive aca porque aportes tenia el mismo defecto en el alta de proveedores de pago. Las demas parejas
 * sin validador las rechaza {@code scripts/verificar_contratos_limites.py}.
 *
 * <p>Se registra en {@code META-INF/services}: Hibernate Validator lo encuentra solo, tambien en los cortes web.
 */
public class LargoDeUri implements ConstraintValidator<Size, URI> {

    private int minimo;
    private int maximo;

    @Override
    public void initialize(Size tamano) {
        this.minimo = tamano.min();
        this.maximo = tamano.max();
    }

    @Override
    public boolean isValid(URI valor, ConstraintValidatorContext contexto) {
        if (valor == null) {
            return true;
        }
        int largo = valor.toString().length();
        return largo >= minimo && largo <= maximo;
    }
}
