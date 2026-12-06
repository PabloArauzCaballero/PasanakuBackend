package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * El filtro automatico de CU-141/CU-142 en sus tres niveles (regla 65): correcto, limite e invalido. Todos los
 * telefonos, correos y documentos de esta prueba son SINTETICOS (no pertenecen a nadie).
 */
class FiltroDeTextoTest {

    @Nested
    @DisplayName("correcto")
    class Correcto {

        @Test
        @DisplayName("un texto limpio sale igual y sin marca de filtrado")
        void textoLimpio() {
            var r = FiltroDeTexto.filtrar("Llegó rápido y el café está muy rico.");
            assertThat(r.texto()).isEqualTo("Llegó rápido y el café está muy rico.");
            assertThat(r.filtrado()).isFalse();
            assertThat(r.vacio()).isFalse();
        }

        @Test
        @DisplayName("un celular de ocho dígitos se enmascara y se marca")
        void telefono() {
            var r = FiltroDeTexto.filtrar("Escribime al 71234567 para otro pedido");
            assertThat(r.texto()).isEqualTo("Escribime al *** para otro pedido");
            assertThat(r.filtrado()).isTrue();
        }

        @Test
        @DisplayName("un correo se enmascara")
        void correo() {
            var r = FiltroDeTexto.filtrar("mi correo es cliente.prueba+tienda@ejemplo.com.bo, avisen");
            assertThat(r.texto()).isEqualTo("mi correo es ***, avisen");
            assertThat(r.filtrado()).isTrue();
        }

        @Test
        @DisplayName("un documento con sigla se enmascara aunque tenga pocos dígitos")
        void documento() {
            assertThat(FiltroDeTexto.filtrar("mi CI 12345 por si acaso").texto())
                    .isEqualTo("mi *** por si acaso");
            assertThat(FiltroDeTexto.filtrar("C.I.: 4455667").texto()).isEqualTo("***");
            assertThat(FiltroDeTexto.filtrar("NIT 1020304050").texto()).isEqualTo("***");
        }

        @Test
        @DisplayName("una grosería se enmascara sin importar mayúsculas ni acentos")
        void groseria() {
            var r = FiltroDeTexto.filtrar("Un IMBÉCIL el repartidor");
            assertThat(r.texto()).isEqualTo("Un *** el repartidor");
            assertThat(r.filtrado()).isTrue();
        }
    }

    @Nested
    @DisplayName("límite")
    class Limite {

        @Test
        @DisplayName("un precio de cinco dígitos no es un teléfono")
        void precioCorto() {
            var r = FiltroDeTexto.filtrar("Pagué 120.00 y valió la pena");
            assertThat(r.texto()).isEqualTo("Pagué 120.00 y valió la pena");
            assertThat(r.filtrado()).isFalse();
        }

        @Test
        @DisplayName("seis dígitos pasan; siete con separadores y prefijo internacional se enmascaran")
        void bordeDeDigitos() {
            assertThat(FiltroDeTexto.filtrar("pedido 123456").filtrado()).isFalse();
            var siete = FiltroDeTexto.filtrar("llamá al 2245678");
            assertThat(siete.texto())
                    .as("siete dígitos seguidos sin sigla (un fijo o un carnet) ya se enmascaran")
                    .isEqualTo("llamá al ***");
            assertThat(siete.filtrado()).isTrue();
            assertThat(FiltroDeTexto.filtrar("+591 7 123-4567").texto()).isEqualTo("***");
            assertThat(FiltroDeTexto.filtrar("(2) 244-1234").texto()).isEqualTo("***");
        }

        @Test
        @DisplayName("el plural de una grosería se enmascara; una palabra que la contiene no")
        void plurales() {
            assertThat(FiltroDeTexto.filtrar("son unos idiotas").texto()).isEqualTo("son unos ***");
            assertThat(FiltroDeTexto.filtrar("caracoles y computadora").filtrado())
                    .isFalse();
        }

        @Test
        @DisplayName("los espacios de los extremos se recortan sin marcar filtrado")
        void espacios() {
            var r = FiltroDeTexto.filtrar("   bien   ");
            assertThat(r.texto()).isEqualTo("bien");
            assertThat(r.filtrado()).isFalse();
        }

        @Test
        @DisplayName("varios datos en el mismo texto se enmascaran todos")
        void varios() {
            var r = FiltroDeTexto.filtrar("llamá al 76543210 o escribí a x@y.bo, carajo");
            assertThat(r.texto()).isEqualTo("llamá al *** o escribí a ***, ***");
        }
    }

    @Nested
    @DisplayName("inválido")
    class Invalido {

        @ParameterizedTest
        @ValueSource(strings = {"71234567", "  carajo!!  ", "a@b.co", "***", "", "   ", "?!"})
        @DisplayName("si no queda nada propio de la persona, el texto está vacío")
        void quedaVacio(String texto) {
            assertThat(FiltroDeTexto.filtrar(texto).vacio()).isTrue();
        }

        @Test
        @DisplayName("nulo no es un texto: lo decide quien llama")
        void nulo() {
            assertThatThrownBy(() -> FiltroDeTexto.filtrar(null)).isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("una máscara con texto alrededor no está vacía")
        void noVacio() {
            assertThat(FiltroDeTexto.filtrar("ok 71234567").vacio()).isFalse();
        }
    }
}
