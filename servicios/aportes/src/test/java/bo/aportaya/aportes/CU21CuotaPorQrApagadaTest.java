package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Como nace: apagado no emite nada, ni siquiera para la cuota propia. */
@TestPropertySource(properties = "aportaya.aportes.cuota-por-qr.habilitado=false")
class CU21CuotaPorQrApagadaTest extends BaseDeCuotaPorQr {

    @Test
    @DisplayName(
            "Dado el cobro por QR apagado · Cuando alguien pide el QR de su cuota · Entonces se rechaza con AP-CU21-21 sin emitir nada")
    void apagado() {
        Http r = pedir(UUID.randomUUID());

        exigir(r, 422);
        assertThat(r.texto("codigo")).isEqualTo("AP-CU21-21");
        assertThat(ordenes()).isZero();
        org.mockito.Mockito.verifyNoInteractions(grupos);
    }

    @Test
    @DisplayName("Dado el cobro por QR apagado · Cuando la app lee la cuota · Entonces el servidor no lo ofrece")
    void noSeOfrece() {
        assertThat(seOfrece(dueno())).isFalse();
    }
}
