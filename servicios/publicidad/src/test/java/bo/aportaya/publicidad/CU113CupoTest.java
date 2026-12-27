package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.aplicacion.CU113EntregarAnuncio.Entrada;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-113 · el cupo de un espacio es de anuncios que se turnan, no de vistas. */
class CU113CupoTest extends EscenarioDeCampana {

    @Test
    @DisplayName(
            "Dado un espacio con su cupo de anuncios completo · Cuando se lo vuelve a pedir · Entonces se sigue mostrando uno de los que ya se turnan")
    void elQueYaOcupaLugarSigue() {
        UUID deUno =
                fixtura.espacio("ESP-UNO-" + UUID.randomUUID().toString().substring(0, 6), "PUSH_PATROCINADO", 1, true);
        campanaEnAireEn(deUno, "500.00", "50.00", "20.00");

        var una = transaccion.execute(t -> entregaCU.entregar(new Entrada(deUno, null), operaciones));
        var otra = transaccion.execute(t -> entregaCU.entregar(new Entrada(deUno, null), operaciones));

        assertThat(otra.anuncioId()).isEqualTo(una.anuncioId());
    }
}
