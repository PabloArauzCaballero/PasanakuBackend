package bo.aportaya.publicidad.dominio;

import java.util.Arrays;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/**
 * A quien se le muestra un anuncio (ADR-087). Lista cerrada de criterios que el servicio sabe comprobar con datos propios:
 * no hay ciudad ni edad porque publicidad no tiene ese dato, y uno que no se comprueba seria una promesa falsa a quien
 * paga.
 */
public enum PublicoDeAnuncio {
    TODAS(false),
    ANDROID(false),
    IPHONE(false),
    COMPRO_EN_LA_TIENDA(true),
    SIN_COMPRAS(true);

    private final boolean usaElHistorialDeCompras;

    PublicoDeAnuncio(boolean usaElHistorialDeCompras) {
        this.usaElHistorialDeCompras = usaElHistorialDeCompras;
    }

    public boolean usaElHistorialDeCompras() {
        return usaElHistorialDeCompras;
    }

    public static Optional<PublicoDeAnuncio> de(String codigo) {
        return Arrays.stream(values()).filter(p -> p.name().equals(codigo)).findFirst();
    }

    /**
     * @param plataforma la que dice la app, o nulo si no se sabe: entonces no entra en un publico por telefono
     * @param comproEnLaTienda se pregunta solo si hace falta
     */
    public boolean incluye(String plataforma, BooleanSupplier comproEnLaTienda) {
        return switch (this) {
            case TODAS -> true;
            case ANDROID, IPHONE -> name().equals(plataforma);
            case COMPRO_EN_LA_TIENDA -> comproEnLaTienda.getAsBoolean();
            case SIN_COMPRAS -> !comproEnLaTienda.getAsBoolean();
        };
    }
}
