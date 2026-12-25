package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.CifradoDeContacto.Cifrado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CifradoDeContactoTest {

    private static final String UNA = "1:llave-de-contacto-de-prueba-numero-uno";
    private static final String DOS = "2:llave-de-contacto-de-prueba-numero-dos";
    private static final UUID PERSONA = UUID.fromString("0f000000-0000-4000-8000-000000000001");

    @Test
    @DisplayName("al rotar se sigue leyendo lo cifrado con la llave anterior y se cifra con la nueva")
    void rota() {
        Cifrado viejo = new CifradoDeContacto(UNA, "1").cifrar(PERSONA, " Ana@Correo.example ");
        var rotado = new CifradoDeContacto(UNA + "," + DOS, "2");

        assertThat(viejo.version()).isEqualTo(1);
        assertThat(rotado.descifrar(PERSONA, viejo)).isEqualTo("ana@correo.example");
        assertThat(rotado.cifrar(PERSONA, "a@b.example").version()).isEqualTo(2);
        assertThatThrownBy(() -> new CifradoDeContacto(DOS, "2").descifrar(PERSONA, viejo))
                .hasMessageContaining("version 1");
    }

    @Test
    @DisplayName("no se descifra para otra persona, con otra version ni si alguien toco el texto")
    void autenticado() {
        var cifrado = new CifradoDeContacto(UNA + "," + DOS, "1");
        Cifrado sobre = cifrado.cifrar(PERSONA, "a@b.example");
        assertThatThrownBy(() -> cifrado.descifrar(UUID.randomUUID(), sobre)).isInstanceOf(SecurityException.class);
        assertThatThrownBy(() -> cifrado.descifrar(PERSONA, new Cifrado(2, sobre.texto())))
                .isInstanceOf(SecurityException.class);
        char cambiado = sobre.texto().charAt(12) == 'A' ? 'B' : 'A';
        String tocado =
                sobre.texto().substring(0, 12) + cambiado + sobre.texto().substring(13);
        assertThatThrownBy(() -> cifrado.descifrar(PERSONA, new Cifrado(1, tocado)))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    @DisplayName("sin llaves queda apagado; mal configurado no arranca y no muestra la llave")
    void configuracion() {
        assertThat(new CifradoDeContacto("", "").encendido()).isFalse();
        for (String[] mala : new String[][] {
            {"1:corta", "1"},
            {UNA, "2"},
            {UNA, ""},
            {UNA + "," + UNA, "1"},
            {"x:" + "a".repeat(40), "1"},
            {"a".repeat(40), "1"}
        }) {
            assertThatThrownBy(() -> new CifradoDeContacto(mala[0], mala[1]))
                    .isInstanceOf(IllegalStateException.class)
                    .message()
                    .doesNotContain("numero-uno", "corta\"", "aaaa");
        }
    }
}
