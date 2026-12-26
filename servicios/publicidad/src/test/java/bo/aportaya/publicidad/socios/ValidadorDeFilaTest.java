package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.dominio.ValidadorDeFila;
import bo.aportaya.publicidad.socios.dominio.ValidadorDeFila.ErrorDeCelda;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S2.M2 · la validacion por celda de CU-144 en sus tres niveles: correcto (fila completa sin errores), limite (precio
 * 0.01, entrega 1 y 30, texto de 300, stock vacio, vigencia de manana) e invalido (12,5 FORMATO, 0.00, 31 dias,
 * categoria inactiva, imagen ausente o no admitida, titulo repetido, fecha pasada o ilegible).
 */
class ValidadorDeFilaTest {

    static final LocalDate HOY = LocalDate.of(2026, 12, 5);
    static final Set<String> CATEGORIAS = Set.of("HOGAR");
    static final Map<String, String> IMAGENES = new HashMap<>();

    static {
        IMAGENES.put("a.jpg", "image/jpeg");
        IMAGENES.put("b.gif", null);
    }

    static Map<String, String> fila(String columna, String valor) {
        Map<String, String> f = new HashMap<>(Map.of(
                "titulo",
                "Taza",
                "precio",
                "12.50",
                "entregaEstimadaDias",
                "3",
                "categoria",
                "HOGAR",
                "imagen",
                "a.jpg"));
        f.put(columna, valor);
        return f;
    }

    static List<ErrorDeCelda> validar(Map<String, String> f) {
        return ValidadorDeFila.validar(f, CATEGORIAS, IMAGENES, Set.of("repetido"), HOY);
    }

    @Test
    @DisplayName("correcto: una fila completa no tiene errores")
    void correcta() {
        assertThat(validar(fila("texto", "Ceramica"))).isEmpty();
    }

    @Test
    @DisplayName("límite: precio 0.01, entrega 1 y 30, texto de 300, stock vacío y vigencia de mañana son válidos")
    void limites() {
        assertThat(validar(fila("precio", "0.01"))).isEmpty();
        assertThat(validar(fila("entregaEstimadaDias", "1"))).isEmpty();
        assertThat(validar(fila("entregaEstimadaDias", "30"))).isEmpty();
        assertThat(validar(fila("texto", "x".repeat(300)))).isEmpty();
        assertThat(validar(fila("stock", null))).isEmpty();
        assertThat(validar(fila("vigenteHasta", "2026-12-06"))).isEmpty();
    }

    @Test
    @DisplayName("inválido: 12,5 es FORMATO en precio; 0.00 y 31 días FUERA_DE_RANGO; texto de 301 FUERA_DE_RANGO")
    void formatoYRango() {
        assertThat(validar(fila("precio", "12,5")))
                .containsExactly(new ErrorDeCelda(
                        "precio", "FORMATO", "El precio va con punto y dos decimales, por ejemplo 12.50."));
        assertThat(validar(fila("precio", "12.5")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("FORMATO");
        assertThat(validar(fila("precio", "0.00")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("FUERA_DE_RANGO");
        assertThat(validar(fila("entregaEstimadaDias", "31")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("FUERA_DE_RANGO");
        assertThat(validar(fila("texto", "x".repeat(301))))
                .extracting(ErrorDeCelda::columna)
                .containsExactly("texto");
        assertThat(validar(fila("stock", "-1")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("FORMATO");
    }

    @Test
    @DisplayName(
            "inválido: obligatorios vacíos, categoría inactiva, imagen ausente o no admitida, título repetido, fecha pasada")
    void restoDeCodigos() {
        assertThat(validar(fila("titulo", null)))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("OBLIGATORIO");
        assertThat(validar(fila("titulo", "Va")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("FUERA_DE_RANGO");
        assertThat(validar(fila("titulo", "Pan"))).isEmpty();
        assertThat(validar(fila("categoria", "JUGUETES")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("CATEGORIA_DESCONOCIDA");
        assertThat(validar(fila("imagen", "z.jpg")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("IMAGEN_FALTANTE");
        assertThat(validar(fila("imagen", "b.gif")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("IMAGEN_NO_ADMITIDA");
        assertThat(validar(fila("titulo", "Repetido")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("DUPLICADO");
        assertThat(validar(fila("vigenteHasta", "2026-12-05")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("FUERA_DE_RANGO");
        assertThat(validar(fila("vigenteHasta", "05/12/2027")))
                .extracting(ErrorDeCelda::codigo)
                .containsExactly("FORMATO");
    }
}
