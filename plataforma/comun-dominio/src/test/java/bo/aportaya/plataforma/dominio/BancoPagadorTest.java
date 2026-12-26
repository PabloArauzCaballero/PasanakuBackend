package bo.aportaya.plataforma.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.BancoPagador.Estado;
import bo.aportaya.plataforma.dominio.BancoPagador.MotivoDeRechazo;
import bo.aportaya.plataforma.dominio.BancoPagador.Respuesta;
import bo.aportaya.plataforma.dominio.BancoPagador.Salida;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class BancoPagadorTest {

    private static final UUID CLAVE = UUID.randomUUID();
    private static final Dinero CIEN = Dinero.de("100.00", Moneda.BOB);
    private static final Optional<MotivoDeRechazo> SIN_MOTIVO = Optional.empty();
    private static final Optional<OffsetDateTime> SIN_FECHA = Optional.empty();

    private static Respuesta respuesta(
            Estado estado, Optional<MotivoDeRechazo> motivo, Optional<OffsetDateTime> pagadaEn) {
        return new Respuesta(CLAVE, "B-1", CIEN, estado, motivo, pagadaEn);
    }

    @Test
    @DisplayName("una respuesta es de una salida si coinciden la clave, el importe y la moneda")
    void esDe() {
        var r = respuesta(Estado.EN_CURSO, SIN_MOTIVO, SIN_FECHA);
        UUID destino = UUID.randomUUID();

        assertThat(r.esDe(new Salida(CLAVE, CIEN, destino))).isTrue();
        assertThat(r.esDe(new Salida(UUID.randomUUID(), CIEN, destino))).isFalse();
        assertThat(r.esDe(new Salida(CLAVE, Dinero.de("100.01", Moneda.BOB), destino)))
                .isFalse();
        assertThat(r.esDe(new Salida(CLAVE, Dinero.de("100.00", Moneda.USD), destino)))
                .isFalse();
    }

    @Test
    @DisplayName(
            "rechaza un estado sin lo que le corresponde: pagada sin fecha, rechazada sin motivo, en curso con cualquiera")
    void coherencia() {
        var ahora = Optional.of(OffsetDateTime.now());
        var motivo = Optional.of(MotivoDeRechazo.SIN_EXPLICAR);

        assertThat(respuesta(Estado.PAGADA, SIN_MOTIVO, ahora).pagadaEn()).isPresent();
        assertThat(respuesta(Estado.RECHAZADA, motivo, SIN_FECHA).motivo()).isPresent();
        assertThatThrownBy(() -> respuesta(Estado.PAGADA, SIN_MOTIVO, SIN_FECHA))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> respuesta(Estado.RECHAZADA, SIN_MOTIVO, SIN_FECHA))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> respuesta(Estado.EN_CURSO, SIN_MOTIVO, ahora))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> respuesta(Estado.EN_CURSO, motivo, SIN_FECHA))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
