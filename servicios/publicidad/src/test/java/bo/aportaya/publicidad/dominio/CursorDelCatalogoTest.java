package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-140 · el cursor opaco del catalogo, atado al orden y a los filtros: correcto, limite e invalido. */
class CursorDelCatalogoTest {

    private static final UUID ID = UUID.fromString("c0000000-0000-4000-8000-0000000000a1");
    private static final String HUELLA =
            CursorDelCatalogo.huellaDe(Optional.of("cafe"), Optional.empty(), Optional.empty());

    @Test
    @DisplayName("correcto: cada orden ida y vuelta conserva sus claves con su tipo")
    void idaYVuelta() {
        var fecha = OffsetDateTime.of(2026, 12, 5, 10, 0, 0, 123_456_000, ZoneOffset.UTC);
        var recientes = CursorDelCatalogo.recientes(HUELLA, fecha, ID);
        assertThat(CursorDelCatalogo.leer(recientes.codificar(), OrdenDelCatalogo.RECIENTES, HUELLA)
                        .claves())
                .containsExactly(fecha, ID);

        var precio = CursorDelCatalogo.porPrecio(OrdenDelCatalogo.PRECIO_DESC, HUELLA, new BigDecimal("120.50"), ID);
        assertThat(CursorDelCatalogo.leer(precio.codificar(), OrdenDelCatalogo.PRECIO_DESC, HUELLA)
                        .claves())
                .containsExactly(new BigDecimal("120.50"), ID);

        var calificacion = CursorDelCatalogo.porCalificacion(HUELLA, new BigDecimal("4.5"), 12, ID);
        assertThat(CursorDelCatalogo.leer(calificacion.codificar(), OrdenDelCatalogo.MEJOR_CALIFICADOS, HUELLA)
                        .claves())
                .containsExactly(new BigDecimal("4.5"), 12L, ID);
    }

    @Test
    @DisplayName("correcto: despuesDe toma de la ultima fila solo las claves de su orden")
    void despuesDeLaUltimaFila() {
        var fecha = OffsetDateTime.of(2026, 12, 5, 10, 0, 0, 0, ZoneOffset.UTC);
        var precio = new BigDecimal("12.50");
        var promedio = new BigDecimal("4.5");
        assertThat(CursorDelCatalogo.despuesDe(OrdenDelCatalogo.RECIENTES, HUELLA, fecha, precio, promedio, 3, 0, ID)
                        .claves())
                .containsExactly(fecha, ID);
        assertThat(CursorDelCatalogo.despuesDe(OrdenDelCatalogo.PRECIO_DESC, HUELLA, fecha, precio, promedio, 3, 0, ID)
                        .claves())
                .containsExactly(precio, ID);
        assertThat(CursorDelCatalogo.despuesDe(
                                OrdenDelCatalogo.MEJOR_CALIFICADOS, HUELLA, fecha, precio, promedio, 3, 0, ID)
                        .claves())
                .containsExactly(promedio, 3L, ID);
    }

    @Test
    @DisplayName("limite: sin resenas el promedio del cursor es -1, y el texto entra en los 200 del contrato")
    void bordes() {
        var sinResenas = CursorDelCatalogo.porCalificacion(HUELLA, new BigDecimal("-1"), 0, ID);
        String texto = sinResenas.codificar();
        assertThat(texto)
                .hasSizeLessThanOrEqualTo(CursorDelCatalogo.LARGO_MAXIMO)
                .doesNotContain("=", "+", "/");
        assertThat(CursorDelCatalogo.leer(texto, OrdenDelCatalogo.MEJOR_CALIFICADOS, HUELLA)
                        .claves())
                .containsExactly(new BigDecimal("-1"), 0L, ID);
        // El precio mas alto que admite NUMERIC(14,2) tambien entra.
        var caro =
                CursorDelCatalogo.porPrecio(OrdenDelCatalogo.PRECIO_ASC, HUELLA, new BigDecimal("999999999999.99"), ID);
        assertThat(caro.codificar()).hasSizeLessThanOrEqualTo(CursorDelCatalogo.LARGO_MAXIMO);
    }

    @Test
    @DisplayName("invalido: el cursor de otro orden o de otros filtros es AP-CU140-05")
    void otroOrdenOtrosFiltros() {
        String precio = CursorDelCatalogo.porPrecio(OrdenDelCatalogo.PRECIO_ASC, HUELLA, BigDecimal.TEN, ID)
                .codificar();
        assertInvalido(() -> CursorDelCatalogo.leer(precio, OrdenDelCatalogo.PRECIO_DESC, HUELLA));
        assertInvalido(() -> CursorDelCatalogo.leer(precio, OrdenDelCatalogo.RECIENTES, HUELLA));
        String otraHuella = CursorDelCatalogo.huellaDe(Optional.of("te"), Optional.empty(), Optional.empty());
        assertInvalido(() -> CursorDelCatalogo.leer(precio, OrdenDelCatalogo.PRECIO_ASC, otraHuella));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "no es base64 !!", "x", "djEKUkVDSUVOVEVT"})
    @DisplayName("invalido: un texto ilegible o incompleto es AP-CU140-05")
    void ilegible(String texto) {
        assertInvalido(() -> CursorDelCatalogo.leer(texto, OrdenDelCatalogo.RECIENTES, HUELLA));
    }

    @Test
    @DisplayName("invalido: claves con el tipo cambiado, otra version, negativo o largo excesivo son AP-CU140-05")
    void manipulado() {
        assertInvalido(() -> leer("v1\nPRECIO_ASC\n" + HUELLA + "\n1e9\n" + ID, OrdenDelCatalogo.PRECIO_ASC));
        assertInvalido(() -> leer("v1\nPRECIO_ASC\n" + HUELLA + "\n10.00\nno-es-uuid", OrdenDelCatalogo.PRECIO_ASC));
        assertInvalido(() -> leer("v2\nPRECIO_ASC\n" + HUELLA + "\n10.00\n" + ID, OrdenDelCatalogo.PRECIO_ASC));
        assertInvalido(() ->
                leer("v1\nMEJOR_CALIFICADOS\n" + HUELLA + "\n4.0\n-3\n" + ID, OrdenDelCatalogo.MEJOR_CALIFICADOS));
        assertInvalido(() -> leer("v1\nRECIENTES\n" + HUELLA + "\nayer\n" + ID, OrdenDelCatalogo.RECIENTES));
        assertInvalido(() -> CursorDelCatalogo.leer("a".repeat(201), OrdenDelCatalogo.RECIENTES, HUELLA));
        assertInvalido(() -> CursorDelCatalogo.leer(null, OrdenDelCatalogo.RECIENTES, HUELLA));
    }

    @Test
    @DisplayName("invalido: armar un cursor con menos claves de las que pide su orden es un error de programacion")
    void clavesIncompletas() {
        assertThatThrownBy(() -> new CursorDelCatalogo(OrdenDelCatalogo.MEJOR_CALIFICADOS, HUELLA, List.of(ID)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("correcto: la huella cambia con cualquier filtro y distingue ausente de vacio")
    void huella() {
        assertThat(CursorDelCatalogo.huellaDe(Optional.of("cafe"), Optional.empty()))
                .isNotEqualTo(CursorDelCatalogo.huellaDe(Optional.of("cafe"), Optional.of("ALMACEN")))
                .isNotEqualTo(CursorDelCatalogo.huellaDe(Optional.of("cafe"), Optional.of("")))
                .isEqualTo(CursorDelCatalogo.huellaDe(Optional.of("cafe"), Optional.empty()))
                .hasSize(16);
    }

    @Test
    @DisplayName("correcto: la huella de CU-140 cambia con cada una de sus 7 posiciones, y el mismo valor en otra"
            + " posicion da otra huella")
    void huellaPorPosicion() {
        var vistas = new java.util.HashSet<String>();
        vistas.add(CursorDelCatalogo.HUELLA_SIN_FILTROS);
        for (int i = 0; i < 7; i++) {
            Optional<?>[] filtros = new Optional<?>[7];
            java.util.Arrays.fill(filtros, Optional.empty());
            filtros[i] = Optional.of("5");
            assertThat(vistas.add(CursorDelCatalogo.huellaDe(filtros)))
                    .as("posicion %d", i)
                    .isTrue();
        }
        assertThat(vistas).hasSize(8);
    }

    private static CursorDelCatalogo leer(String plano, OrdenDelCatalogo orden) {
        String texto = Base64.getUrlEncoder().withoutPadding().encodeToString(plano.getBytes(StandardCharsets.UTF_8));
        return CursorDelCatalogo.leer(texto, orden, HUELLA);
    }

    private static void assertInvalido(org.assertj.core.api.ThrowableAssert.ThrowingCallable llamada) {
        assertThatThrownBy(llamada).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo("AP-CU140-05"));
    }
}
