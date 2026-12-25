package bo.aportaya.entregas.dominio;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static bo.aportaya.plataforma.dominio.Moneda.USD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.dominio.puertos.DeudaCubiertaPorElFondo.Linea;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** D23 · las deducciones de la entrega, en los tres niveles del contrato (regla 65). Importes sinteticos. */
class DeduccionesDeLaEntregaTest {

    private static Linea deuda(String monto) {
        return new Linea(UUID.randomUUID(), Dinero.de(monto, BOB));
    }

    private static Dinero suma(List<Linea> l) {
        return l.stream().map(Linea::monto).reduce(Dinero.cero(BOB), Dinero::mas);
    }

    @Test
    void correcto_dosDeudasSeDescuentanUnaLineaCadaUna() {
        var d = List.of(deuda("100.00"), deuda("25.50"));

        var r = DeduccionesDeLaEntrega.acotar(Dinero.de("6000.00", BOB), d);

        assertThat(r).hasSize(2).isEqualTo(d);
        assertThat(suma(r)).isEqualTo(Dinero.de("125.50", BOB));
    }

    @Test
    void limite_sinDeudaNoHayDeduccion_ydeudaIgualALaBolsaDejaNetoCero() {
        assertThat(DeduccionesDeLaEntrega.acotar(Dinero.de("6000.00", BOB), List.of()))
                .isEmpty();
        assertThat(DeduccionesDeLaEntrega.acotar(Dinero.de("6000.00", BOB), List.of(deuda("0.00"))))
                .isEmpty();
        var r = DeduccionesDeLaEntrega.acotar(Dinero.de("6000.00", BOB), List.of(deuda("6000.00")));
        assertThat(suma(r)).isEqualTo(Dinero.de("6000.00", BOB));
    }

    @Test
    void limite_laSumaNuncaSuperaLaBolsa_laUltimaSeRecorta_yLasSiguientesQuedanFuera() {
        var r = DeduccionesDeLaEntrega.acotar(
                Dinero.de("100.00", BOB), List.of(deuda("70.00"), deuda("50.00"), deuda("10.00")));

        assertThat(r).hasSize(2);
        assertThat(r.get(1).monto()).isEqualTo(Dinero.de("30.00", BOB));
        assertThat(suma(r)).isEqualTo(Dinero.de("100.00", BOB));
    }

    @Test
    void invalido_otraMonedaOImporteNegativoSeRechazan() {
        var usd = new Linea(UUID.randomUUID(), Dinero.de("10.00", USD));
        assertThatThrownBy(() -> DeduccionesDeLaEntrega.acotar(Dinero.de("100.00", BOB), List.of(usd)))
                .isInstanceOf(ErrorDeDominio.class);
        var negativa = new Linea(UUID.randomUUID(), Dinero.de("-1.00", BOB));
        assertThatThrownBy(() -> DeduccionesDeLaEntrega.acotar(Dinero.de("100.00", BOB), List.of(negativa)))
                .isInstanceOf(ErrorDeDominio.class);
    }
}
