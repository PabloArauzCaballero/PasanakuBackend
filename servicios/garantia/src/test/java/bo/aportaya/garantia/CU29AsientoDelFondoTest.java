package bo.aportaya.garantia;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.AsientoDeDevolucionDelFondo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** D24 · el fondo propone su asiento de devolucion; el mayor lo registra. Importes sinteticos. */
class CU29AsientoDelFondoTest {

    @Test
    @DisplayName(
            "Dado un fondo que devuelve un total mayor que cero · Cuando se publica la devolución · Entonces el evento propone un asiento con la reserva del fondo al debe y el saldo de usuarios al haber por ese total")
    void conTotal() {
        var asiento = new AsientoDeDevolucionDelFondo(UUID.randomUUID(), Dinero.de("40.00", BOB));

        var partidas = asiento.partidas();

        assertThat(partidas).hasSize(2);
        assertThat(partidas.get(0))
                .containsEntry("cuenta", "FONDO_DE_GARANTIA")
                .containsEntry("debe", "40.00")
                .containsEntry("haber", "0.00")
                .containsEntry("moneda", "BOB");
        assertThat(partidas.get(1))
                .containsEntry("cuenta", "SALDO_USUARIOS")
                .containsEntry("debe", "0.00")
                .containsEntry("haber", "40.00");
        BigDecimal debe = new BigDecimal(partidas.get(0).get("debe").toString())
                .add(new BigDecimal(partidas.get(1).get("debe").toString()));
        BigDecimal haber = new BigDecimal(partidas.get(0).get("haber").toString())
                .add(new BigDecimal(partidas.get(1).get("haber").toString()));
        assertThat(debe).isEqualByComparingTo(haber);
        assertThat(asiento.comoCarga()).containsEntry("origenTipo", "AJUSTE");
    }

    @Test
    @DisplayName(
            "Dado un fondo que se cierra en cero · Cuando se publica la devolución · Entonces el evento no propone ningún asiento")
    void enCeroYNegativo() {
        var cero = new AsientoDeDevolucionDelFondo(UUID.randomUUID(), Dinero.cero(BOB));
        assertThat(cero.partidas()).isEmpty();
        // Inválido: una devolución negativa no se propone (regla 91.2.2).
        assertThatThrownBy(() -> new AsientoDeDevolucionDelFondo(UUID.randomUUID(), Dinero.de("-1.00", BOB)))
                .isInstanceOf(ErrorDeDominio.class);
    }
}
