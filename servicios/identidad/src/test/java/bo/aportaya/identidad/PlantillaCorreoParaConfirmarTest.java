package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.LigaduraDeRetiro;
import bo.aportaya.identidad.infraestructura.PlantillaCorreoDeVerificacion;
import bo.aportaya.identidad.infraestructura.PlantillaCorreoDeVerificacion.Motivo;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** El correo del codigo dice que se esta por hacer, para que quien no lo pidio lo note (e1 H4.S2.M7). */
class PlantillaCorreoParaConfirmarTest {

    @ParameterizedTest
    @CsvSource({
        "RETIRO, retirar plata",
        "PAGO_QR, pagar con QR",
        "TRANSFERENCIA, transferir plata",
        "COMPRA, pagar una compra",
        "CUENTA_DESTINO, cambiar la cuenta donde cobras",
        "CAMBIO_CUENTA, cambiar datos de tu cuenta",
        "ADMIN, firmar una operacion del backoffice",
    })
    @DisplayName("correcto: el asunto y el texto nombran el acto, y ninguno dice que es para entrar")
    void nombraElActo(String proposito, String acto) {
        Motivo motivo = Motivo.paraConfirmar(proposito);
        String html = PlantillaCorreoDeVerificacion.html("482019", Duration.ofMinutes(10), motivo);

        assertThat(PlantillaCorreoDeVerificacion.asunto(motivo)).isEqualTo("Tu codigo para " + acto);
        assertThat(html)
                .contains("solo si estas por " + acto, "se pidio " + acto, "10 minutos")
                .doesNotContain("iniciar sesion", "Bs", "{{");
    }

    @Test
    @DisplayName("limite: cada proposito que mueve plata tiene su propio texto")
    void ningunoUsaElGenerico() {
        List<String> asuntos = new ArrayList<>();
        for (String proposito : LigaduraDeRetiro.PROPOSITOS) {
            Motivo motivo = Motivo.paraConfirmar(proposito);
            assertThat(motivo).as(proposito).isNotEqualTo(Motivo.CONFIRMACION);
            asuntos.add(PlantillaCorreoDeVerificacion.asunto(motivo));
        }
        assertThat(asuntos).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("invalido: un proposito sin texto propio dice que confirma una operacion, no que es para entrar")
    void desconocido() {
        assertThat(PlantillaCorreoDeVerificacion.asunto(Motivo.paraConfirmar("OTRO")))
                .isEqualTo("Tu codigo para confirmar una operacion");
    }
}
