package bo.aportaya.nucleofinanciero.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.dominio.CobroRecibido.Estado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CobroRecibidoTest {

    private static final OffsetDateTime AYER = OffsetDateTime.of(2026, 12, 31, 10, 0, 0, 0, ZoneOffset.UTC);

    private static RecargaSinAcreditar registro(String monto, String estado, OffsetDateTime resuelta) {
        return new RecargaSinAcreditar(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID().toString(),
                Dinero.de(monto, Moneda.BOB),
                MotivoSinAcreditar.IMPORTE_DISTINTO,
                estado,
                Optional.empty(),
                AYER,
                AYER,
                Optional.ofNullable(resuelta));
    }

    @Test
    @DisplayName("sin registros no hay nada que decir")
    void nada() {
        assertThat(CobroRecibido.de(List.of())).isEmpty();
    }

    @Test
    @DisplayName("lo pendiente manda sobre lo ya resuelto y suma los cobros pendientes")
    void pendienteGana() {
        var cobro = CobroRecibido.de(List.of(
                        registro("10.00", "ACREDITADA", AYER.plusHours(5)),
                        registro("100.00", "PENDIENTE", null),
                        registro("50.50", "PENDIENTE", null)))
                .orElseThrow();

        assertThat(cobro.estado()).isEqualTo(Estado.EN_REVISION);
        assertThat(cobro.monto().monto()).isEqualByComparingTo("150.50");
    }

    @Test
    @DisplayName("sin pendientes dice la ultima resolucion: acreditado o no cobrado")
    void resuelta() {
        var vieja = registro("10.00", "ACREDITADA", AYER.plusHours(1));
        var nueva = registro("20.00", "ANULADA", AYER.plusHours(2));

        assertThat(CobroRecibido.de(List.of(nueva, vieja)).orElseThrow().estado())
                .isEqualTo(Estado.NO_COBRADO);
        assertThat(CobroRecibido.de(List.of(vieja)).orElseThrow().estado()).isEqualTo(Estado.ACREDITADO);
    }
}
