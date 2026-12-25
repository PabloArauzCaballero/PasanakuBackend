package bo.aportaya.notificaciones.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** L11 · The declared variables must be exactly the marks of subject and body (AP-CU80-12). */
class TextoDePlantillaTest {

    private static TextoDePlantilla.Variable v(String nombre, String tipo) {
        return new TextoDePlantilla.Variable(nombre, tipo);
    }

    private static String codigo(Runnable r) {
        try {
            r.run();
            return "sin error";
        } catch (ErrorDeNegocio e) {
            return e.codigo().valor();
        }
    }

    @Test
    @DisplayName("Asunto y cuerpo con sus variables declaradas: valida y guarda la forma de las semillas, ordenada")
    void coincide() {
        var texto = TextoDePlantilla.de(
                "es-BO",
                "Pago {{monto}}",
                "Hola {{nombre}}, vence el {{fecha}}",
                List.of(v("nombre", "string"), v("monto", "money"), v("fecha", "date")));

        texto.validar();

        assertThat(texto.variablesComoJson())
                .isEqualTo("{\"fecha\": \"date\", \"monto\": \"money\", \"nombre\": \"string\"}");
    }

    @Test
    @DisplayName("Sin variables ni marcas: valido, con el objeto vacio")
    void sinVariables() {
        var texto = TextoDePlantilla.de("es", "  ", "Texto fijo", List.of());

        texto.validar();

        assertThat(texto.asunto()).isNull();
        assertThat(texto.variablesComoJson()).isEqualTo("{}");
    }

    @Test
    @DisplayName("Una marca sin declarar, una declarada sin usar o una repetida: AP-CU80-12")
    void inconsistentes() {
        assertThat(codigo(() -> TextoDePlantilla.de("es", null, "Hola {{nombre}}", List.of())
                        .validar()))
                .isEqualTo("AP-CU80-12");
        assertThat(codigo(() -> TextoDePlantilla.de("es", null, "Hola", List.of(v("x", "string")))
                        .validar()))
                .isEqualTo("AP-CU80-12");
        assertThat(codigo(() -> TextoDePlantilla.de("es", null, "{{x}}", List.of(v("x", "string"), v("x", "number")))))
                .isEqualTo("AP-CU80-12");
    }

    @Test
    @DisplayName("Un nombre que escaparia del JSON se rechaza aunque llegue saltando el contrato")
    void nombreFueraDeContrato() {
        var texto = TextoDePlantilla.de("es", null, "{{a}}", List.of(v("a", "string\", \"b")));

        assertThatThrownBy(texto::variablesComoJson).isInstanceOf(ErrorDeNegocio.class);
    }
}
