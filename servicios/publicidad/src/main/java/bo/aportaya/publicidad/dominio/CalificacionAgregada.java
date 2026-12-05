package bo.aportaya.publicidad.dominio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/**
 * El agregado de estrellas de un producto o de un socio (MKT Ola 1, CU-140 y CU-141): cuantas resenas PUBLICADAS
 * hay, cuanto suman y como se reparten de 1 a 5.
 *
 * <p>Es el UNICO lugar donde se decide como se muestra el promedio: un decimal, redondeo {@code HALF_UP} sobre la
 * suma exacta (nunca un doble), y vacio cuando no hay resenas. La tienda (lote L1) y las resenas (lote L2) lo usan
 * los dos, para que el promedio de una tarjeta y el de la pagina de resenas no puedan discrepar.
 *
 * <p>La consulta que lo alimenta cuenta solo {@code estado_moderacion = 'PUBLICADA'}: una resena en revision u
 * oculta no suma ni resta.
 */
public record CalificacionAgregada(long uno, long dos, long tres, long cuatro, long cinco) {

    public CalificacionAgregada {
        if (uno < 0 || dos < 0 || tres < 0 || cuatro < 0 || cinco < 0) {
            throw new IllegalArgumentException("un conteo de estrellas no puede ser negativo");
        }
    }

    /** Sin resenas: cantidad cero y promedio vacio. */
    public static CalificacionAgregada vacia() {
        return new CalificacionAgregada(0, 0, 0, 0, 0);
    }

    /** Cuantas resenas publicadas hay. */
    public long cantidad() {
        return uno + dos + tres + cuatro + cinco;
    }

    /** La suma exacta de estrellas. */
    public long suma() {
        return uno + 2 * dos + 3 * tres + 4 * cuatro + 5 * cinco;
    }

    /** El promedio con un decimal, como cadena ({@code "4.5"}); vacio si no hay resenas. */
    public Optional<String> promedio() {
        long cantidad = cantidad();
        if (cantidad == 0) {
            return Optional.empty();
        }
        return Optional.of(BigDecimal.valueOf(suma())
                .divide(BigDecimal.valueOf(cantidad), 1, RoundingMode.HALF_UP)
                .toPlainString());
    }

    /**
     * El promedio para ordenar y filtrar ({@code MEJOR_CALIFICADOS}, {@code calificacionMin}): el mismo numero que
     * se muestra, para que «4 estrellas o mas» nunca deje afuera una tarjeta que dice 4.0.
     */
    public Optional<BigDecimal> promedioParaComparar() {
        return promedio().map(BigDecimal::new);
    }
}
