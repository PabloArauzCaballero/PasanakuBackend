package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.ConfirmacionDeRecarga.EstadoEnBanco;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.CobroQr;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.Confirmacion;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.SolicitudDeCobro;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** H2.S2.M1: los metodos nuevos del puerto traducen a los viejos, asi los dobles existentes no cambian. */
class ProveedorDeRecargasPorDefectoTest {

    private static final UUID REF = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final OffsetDateTime VENCE = OffsetDateTime.of(2026, 12, 8, 11, 0, 0, 0, ZoneOffset.UTC);
    private static final Dinero MONTO = Dinero.de("250.00", Moneda.BOB);

    private static ProveedorDeRecargas doble(Optional<CobroQr> qr, Confirmacion respuesta) {
        return new ProveedorDeRecargas() {
            @Override
            public Optional<CobroQr> solicitar(UUID referencia, Dinero monto) {
                return qr;
            }

            @Override
            public Confirmacion consultar(UUID referencia) {
                return respuesta;
            }
        };
    }

    private static Confirmacion conf(String estado) {
        boolean paga = "CONFIRMADO".equals(estado);
        return new Confirmacion(
                REF, paga ? UUID.randomUUID() : null, MONTO, estado, paga ? VENCE.minusMinutes(1) : null);
    }

    @Test
    void correcto_emitirCobroTraeElQrYConsultarTraduceElPago() {
        var p = doble(Optional.of(new CobroQr("SIMULADO|APORTAYA|x", "PRUEBA")), conf("CONFIRMADO"));
        var cobro = p.emitirCobro(new SolicitudDeCobro(REF, MONTO, VENCE));
        assertThat(cobro.payloadQr()).contains("SIMULADO|APORTAYA|x");
        assertThat(cobro.simulado()).isTrue();
        assertThat(cobro.referencia()).isEqualTo(REF);
        var c = p.consultarEnBanco(REF);
        assertThat(c.estado()).isEqualTo(EstadoEnBanco.PAGADO);
        assertThat(c.monto()).contains(MONTO);
    }

    @Test
    void limite_sinQrDelProveedorYPendiente() {
        var p = doble(Optional.empty(), conf("PENDIENTE"));
        var cobro = p.emitirCobro(new SolicitudDeCobro(REF, MONTO, VENCE));
        assertThat(cobro.payloadQr()).isEmpty();
        assertThat(cobro.simulado()).isFalse();
        assertThat(p.consultarEnBanco(REF).estado()).isEqualTo(EstadoEnBanco.PENDIENTE);
    }

    @Test
    void invalido_unEstadoDesconocidoDelBancoEsUnErrorNoUnPendiente() {
        var p = doble(Optional.empty(), conf("EN_REVISION"));
        assertThatThrownBy(() -> p.consultarEnBanco(REF)).isInstanceOf(IllegalArgumentException.class);
    }
}
