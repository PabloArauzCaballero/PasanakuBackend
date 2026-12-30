package bo.aportaya.cumplimiento.dominio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.dominio.VentanaDeAcumulacion.Medida;
import bo.aportaya.cumplimiento.dominio.VentanaDeAcumulacion.Operacion;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** La ventana de los articulos 52 y 53, con un umbral SINTETICO de 1.000 en 3 dias. */
class VentanaDeAcumulacionTest {

    private static final LocalDate LUNES = LocalDate.of(2026, 12, 7);
    private static final BigDecimal MIL = new BigDecimal("1000.00");

    private static Operacion op(int dia, String usd) {
        return new Operacion(UUID.randomUUID(), LUNES.plusDays(dia), new BigDecimal(usd));
    }

    private static List<Medida> medir(Map<UUID, UUID> registradas, Operacion... operaciones) {
        return VentanaDeAcumulacion.medir(List.of(operaciones), registradas, 3, o -> Optional.of(MIL));
    }

    private static void espera(Medida medida, String previo, int desde) {
        assertThat(medida.acumuladoPrevio()).isEqualByComparingTo(previo);
        assertThat(medida.desde()).isEqualTo(LUNES.plusDays(desde));
    }

    @Test
    @DisplayName("correcto: 400, 300 y 350 en tres dias suman 1.050 desde el primero")
    void acumulaEnTresDias() {
        var m = medir(Map.of(), op(0, "400"), op(1, "300"), op(2, "350"));
        espera(m.get(2), "700", 0);
    }

    @Test
    @DisplayName("limite: el tercer dia entra y el cuarto ya no")
    void bordeDeLaVentana() {
        espera(medir(Map.of(), op(0, "600"), op(2, "300")).get(1), "600", 0);
        espera(medir(Map.of(), op(0, "600"), op(3, "300")).get(1), "0", 3);
    }

    @Test
    @DisplayName("limite: reinicia en la operacion siguiente al cruce, aunque sea el mismo dia")
    void reiniciaPorOperacion() {
        var m = medir(Map.of(), op(0, "1000"), op(0, "600"), op(1, "300"));
        espera(m.get(1), "0", 0);
        espera(m.get(2), "600", 0);
    }

    @Test
    @DisplayName("limite: lo ya registrado cierra la ventana aunque con el tardio las cuentas den otra cosa")
    void loRegistradoManda() {
        var tardia = op(0, "600");
        var media = op(1, "500");
        var registrada = op(2, "600");
        UUID registro = UUID.randomUUID();
        var despues = op(2, "100");
        var m = medir(Map.of(registrada.transaccionId(), registro), tardia, media, registrada, despues);
        espera(m.get(1), "600", 0);
        espera(m.get(3), "0", 2);
        assertThat(m.get(3).cierreAnterior()).contains(registro);
    }

    @Test
    @DisplayName("invalido: sin umbral que rigiera ese dia no hay cruce, y sin operaciones no hay medidas")
    void sinUmbral() {
        var m = VentanaDeAcumulacion.medir(List.of(op(0, "5000"), op(1, "10")), Map.of(), 3, o -> Optional.empty());
        espera(m.get(1), "5000", 0);
        assertThat(medir(Map.of())).isEmpty();
    }

    @Test
    @DisplayName("invalido: una lista que no viene por fecha se rechaza, no se mide mal")
    void desordenada() {
        assertThatThrownBy(() -> medir(Map.of(), op(1, "500"), op(0, "530"), op(2, "500")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
