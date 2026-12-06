package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** CU-140 · la lista blanca de ordenes del catalogo: correcto, limite e invalido. */
class OrdenDelCatalogoTest {

    @Test
    @DisplayName("correcto: cada uno de los cuatro nombres del contrato es su orden, con sus claves de cursor")
    void loDelContrato() {
        assertThat(OrdenDelCatalogo.de("RECIENTES")).isEqualTo(OrdenDelCatalogo.RECIENTES);
        assertThat(OrdenDelCatalogo.de("PRECIO_ASC")).isEqualTo(OrdenDelCatalogo.PRECIO_ASC);
        assertThat(OrdenDelCatalogo.de("PRECIO_DESC")).isEqualTo(OrdenDelCatalogo.PRECIO_DESC);
        assertThat(OrdenDelCatalogo.de("MEJOR_CALIFICADOS")).isEqualTo(OrdenDelCatalogo.MEJOR_CALIFICADOS);
        assertThat(OrdenDelCatalogo.MEJOR_CALIFICADOS.claves()).isEqualTo(3);
        assertThat(OrdenDelCatalogo.PRECIO_ASC.claves()).isEqualTo(2);
    }

    @Test
    @DisplayName("limite: sin orden pedido es RECIENTES, el de 1.1.0")
    void porOmision() {
        assertThat(OrdenDelCatalogo.de(null)).isEqualTo(OrdenDelCatalogo.RECIENTES);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "PRECIO",
                "precio_asc",
                " RECIENTES",
                "RECIENTES ",
                "",
                "id; DROP TABLE x",
                "MEJOR_CALIFICADOS,id"
            })
    @DisplayName("invalido: todo lo que no es exactamente un nombre de la lista es AP-CU140-01")
    void fueraDeLaLista(String pedido) {
        assertThatThrownBy(() -> OrdenDelCatalogo.de(pedido))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU140-01"));
    }
}
