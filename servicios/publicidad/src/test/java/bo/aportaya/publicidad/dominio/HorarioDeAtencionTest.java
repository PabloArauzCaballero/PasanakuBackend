package bo.aportaya.publicidad.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.dominio.HorarioDeAtencion.Tramo;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HorarioDeAtencionTest {

    private static HorarioDeAtencion de(Tramo... tramos) {
        return new HorarioDeAtencion(List.of(tramos));
    }

    @Test
    @DisplayName("correcto: con corte de mediodia, tramos que se tocan, hasta las 24:00 y vacio; queda ordenado")
    void validos() {
        var h = de(new Tramo(2, "14:00", "24:00"), new Tramo(1, "14:30", "18:30"), new Tramo(1, "08:00", "14:30"));
        assertThat(h.primerTramoInvalido()).isEmpty();
        assertThat(h.tramos()).extracting(Tramo::abre).containsExactly("08:00", "14:30", "14:00");
        assertThat(de().primerTramoInvalido()).isEmpty();
        assertThat(de(new Tramo(1, "20:00", "22:00"), new Tramo(2, "08:00", "09:00"))
                        .primerTramoInvalido())
                .as("otro dia no se pisa")
                .isEmpty();
    }

    @Test
    @DisplayName("invalido: cierra antes o a la misma hora, o se pisa por un minuto")
    void invalidos() {
        assertThat(de(new Tramo(1, "10:00", "09:00")).primerTramoInvalido()).isPresent();
        assertThat(de(new Tramo(1, "10:00", "10:00")).primerTramoInvalido()).isPresent();
        assertThat(de(new Tramo(1, "08:00", "12:01"), new Tramo(1, "12:00", "13:00"))
                        .primerTramoInvalido())
                .contains(new Tramo(1, "12:00", "13:00"));
    }
}
