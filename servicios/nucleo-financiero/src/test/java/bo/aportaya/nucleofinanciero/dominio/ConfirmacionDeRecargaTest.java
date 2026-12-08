package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.ConfirmacionDeRecarga.EstadoEnBanco;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ConfirmacionDeRecargaTest {

    private static final UUID REF = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    void unEstadoDesconocidoNoSePuedeConstruir() {
        assertThatThrownBy(() -> EstadoEnBanco.de("EN_REVISION")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EstadoEnBanco.de("")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> EstadoEnBanco.de(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void reconoceLosTresEstadosYElSinonimoConfirmado() {
        assertThat(EstadoEnBanco.de("pendiente")).isEqualTo(EstadoEnBanco.PENDIENTE);
        assertThat(EstadoEnBanco.de("PAGADO")).isEqualTo(EstadoEnBanco.PAGADO);
        assertThat(EstadoEnBanco.de("CONFIRMADO")).isEqualTo(EstadoEnBanco.PAGADO);
        assertThat(EstadoEnBanco.de(" RECHAZADO ")).isEqualTo(EstadoEnBanco.RECHAZADO);
    }

    @Test
    void unPagadoSinMontoTransaccionOFechaNoSePuedeConstruir() {
        assertThatThrownBy(() -> new ConfirmacionDeRecarga(
                        REF,
                        EstadoEnBanco.PAGADO,
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty(),
                        Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ConfirmacionDeRecarga(
                        REF,
                        EstadoEnBanco.PAGADO,
                        Optional.of(Dinero.de("10.00", Moneda.BOB)),
                        Optional.empty(),
                        Optional.of(OffsetDateTime.now(ZoneOffset.UTC)),
                        Optional.empty()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void lasFabricasArmanConfirmacionesValidas() {
        var ahora = OffsetDateTime.of(2026, 12, 8, 10, 0, 0, 0, ZoneOffset.UTC);
        var pagado = ConfirmacionDeRecarga.pagado(REF, Dinero.de("250.00", Moneda.BOB), UUID.randomUUID(), ahora);
        assertThat(pagado.estado()).isEqualTo(EstadoEnBanco.PAGADO);
        assertThat(ConfirmacionDeRecarga.pendiente(REF).monto()).isEmpty();
        assertThat(ConfirmacionDeRecarga.rechazado(REF, "sin fondos").motivo()).contains("sin fondos");
    }
}
