package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-09 §5 · tras recuperar la clave no se firma el segundo factor de lo que saca plata, hasta cumplir el plazo. */
class CU09EsperaTrasRecuperarClaveTest extends BaseDeClaveOlvidada {

    @Test
    @DisplayName(
            "rechaza · a 23:59:59 no abre RETIRO ni CAMBIO_CUENTA y dice desde cuando (CUENTA_EN_ESPERA); a las 24:00:00 si")
    void elPlazo() {
        Persona ana = persona();
        fixtura.factor(ana.id(), "TOTP", true, true);
        UUID pedido = pedirCodigo(ana.telefono(), "x");
        OffsetDateTime habilitado =
                confirmar(pedido, correo.ultimo().codigo(), CLAVE_NUEVA).retirosDesde();

        for (Duration paso : new Duration[] {Duration.ZERO, Duration.ofHours(24).minusSeconds(1)}) {
            avanzar(paso);
            for (String proposito : new String[] {"RETIRO", "CAMBIO_CUENTA"}) {
                assertThatThrownBy(() -> abrir(ana, proposito)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU09-13");
                    assertThat(OffsetDateTime.parse(
                                    e.detalle().get("habilitadoDesde").toString()))
                            .isEqualTo(habilitado);
                });
            }
        }
        avanzar(Duration.ofSeconds(1));
        assertThat(abrir(ana, "RETIRO")).isNotNull();
    }

    @Test
    @DisplayName(
            "Dada una persona para la que alguien pidió un código que nadie usó · Cuando quiere retirar · Entonces no hay ninguna espera")
    void pedirNoFrena() {
        Persona ana = persona();
        fixtura.factor(ana.id(), "TOTP", true, true);
        pedirCodigo(ana.telefono(), "x");
        assertThat(abrir(ana, "RETIRO")).isNotNull();
    }

    private Object abrir(Persona quien, String proposito) {
        return servicio.execute(t -> stepUp.abrir(proposito, como(quien.id())));
    }
}
