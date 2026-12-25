package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImagenDeLaTiendaTest {

    private static final UUID PIEZA = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final String U = "b0000000-0000-4000-8000-000000000001";

    @Test
    @DisplayName("un documento del expediente nunca se sirve, aunque una pieza lo nombre")
    void soloImagenesDeProducto() {
        assertThat(ImagenDeLaTienda.servible("socios/" + U + "/productos/" + U)).isTrue();
        assertThat(ImagenDeLaTienda.servible("demo/auriculares")).isTrue();
        for (String no : new String[] {
            "socios/" + U + "/documentos/" + U,
            "socios/" + U + "/catalogo/" + U,
            "socios/" + U + "/productos/../documentos/" + U,
            "kyc/" + U,
            "demo/../socios",
            "socios/sin-imagen",
            "",
            null
        }) {
            assertThat(ImagenDeLaTienda.servible(no)).as("%s", no).isFalse();
            assertThat(ImagenDeLaTienda.url(PIEZA, no)).as("%s", no).isNull();
        }
    }

    @Test
    @DisplayName("la URL nombra la pieza, no el objeto, y cambia si cambia el archivo; una https se respeta")
    void url() {
        String a = ImagenDeLaTienda.url(PIEZA, "demo/uno");
        assertThat(a).startsWith("/api/v1/publicidad/imagenes/" + PIEZA + "?v=").doesNotContain("demo");
        assertThat(ImagenDeLaTienda.url(PIEZA, "demo/dos")).isNotEqualTo(a);
        assertThat(ImagenDeLaTienda.url(PIEZA, "https://cdn.ejemplo.bo/x.png"))
                .isEqualTo("https://cdn.ejemplo.bo/x.png");
        assertThat(ImagenDeLaTienda.url(PIEZA, "javascript:alert(1)")).isNull();
    }
}
