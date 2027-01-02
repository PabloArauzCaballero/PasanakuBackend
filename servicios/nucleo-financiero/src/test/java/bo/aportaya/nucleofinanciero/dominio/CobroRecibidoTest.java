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
        return registro(Dinero.de(monto, Moneda.BOB), estado, resuelta);
    }

    private static RecargaSinAcreditar registro(Dinero monto, String estado, OffsetDateTime resuelta) {
        return new RecargaSinAcreditar(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID().toString(),
                monto,
                MotivoSinAcreditar.IMPORTE_DISTINTO,
                estado,
                Optional.empty(),
                AYER,
                AYER,
                Optional.ofNullable(resuelta));
    }

    private static Optional<CobroRecibido> de(String orden, RecargaSinAcreditar... cobros) {
        return CobroRecibido.de(List.of(cobros), orden, Moneda.BOB);
    }

    @Test
    @DisplayName("sin registros no hay nada que decir")
    void nada() {
        assertThat(de("PENDIENTE")).isEmpty();
    }

    @Test
    @DisplayName("lo pendiente manda sobre lo ya resuelto y suma los cobros pendientes, cualquiera sea la orden")
    void pendienteGana() {
        for (String orden : List.of("PENDIENTE", "EXPIRADA", "ACREDITADA", "RECHAZADA", "REVERSADA")) {
            var cobro = de(
                            orden,
                            registro("10.00", "ACREDITADA", AYER.plusHours(5)),
                            registro("100.00", "PENDIENTE", null),
                            registro("50.50", "PENDIENTE", null))
                    .orElseThrow();

            assertThat(cobro.estado()).isEqualTo(Estado.EN_REVISION);
            assertThat(cobro.monto().monto()).isEqualByComparingTo("150.50");
        }
    }

    // Antes valia la ultima resolucion: un cobro anulado DESPUES de uno acreditado decia «no se cobro» con la plata en el
    // saldo. Lo acreditado no deja de estarlo porque se anule otro cobro, asi que gana sin mirar la fecha.
    @Test
    @DisplayName("acreditado gana a anulado, aunque la anulacion sea posterior")
    void acreditadoGana() {
        var acreditada = registro("10.00", "ACREDITADA", AYER.plusHours(1));
        var anulada = registro("20.00", "ANULADA", AYER.plusHours(2));

        var cobro = de("PENDIENTE", anulada, acreditada).orElseThrow();

        assertThat(cobro.estado()).isEqualTo(Estado.ACREDITADO);
        assertThat(cobro.monto().monto()).isEqualByComparingTo("10.00");
    }

    @Test
    @DisplayName("con la orden acreditada nunca dice «no cobrado»: un segundo cobro anulado no invita a pagar")
    void ordenAcreditadaConSegundoCobroAnulado() {
        assertThat(de("ACREDITADA", registro("20.00", "ANULADA", AYER.plusHours(2))))
                .as("la plata ya entro: no hay nada mas que decir")
                .isEmpty();
    }

    @Test
    @DisplayName("sin nada acreditado y con la orden sin entrar, lo anulado es «no cobrado»")
    void noCobrado() {
        var anulada = registro("20.00", "ANULADA", AYER.plusHours(2));

        for (String orden : List.of("PENDIENTE", "EXPIRADA", "RECHAZADA")) {
            assertThat(de(orden, anulada).orElseThrow().estado()).isEqualTo(Estado.NO_COBRADO);
        }
        assertThat(de("REVERSADA", anulada)).isEmpty();
        assertThat(de("REVERSADA", registro("10.00", "ACREDITADA", AYER))).isEmpty();
    }

    @Test
    @DisplayName("limite: dos monedas no se suman ni rompen; se informa la de la orden")
    void monedasDistintas() {
        var dolares = registro(Dinero.de("20.00", Moneda.USD), "PENDIENTE", null);

        var mezcla = de("PENDIENTE", dolares, registro("100.00", "PENDIENTE", null));

        assertThat(mezcla.orElseThrow().monto()).isEqualTo(Dinero.de("100.00", Moneda.BOB));
        assertThat(de("PENDIENTE", dolares).orElseThrow().monto()).isEqualTo(Dinero.de("20.00", Moneda.USD));
    }
}
