package bo.aportaya.garantia.dominio;

import static bo.aportaya.plataforma.dominio.Moneda.BOB;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.dominio.CierreDelCiclo.Aporte;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** F3.S3.M6 · el reparto del cierre, con divisiones inexactas y con quien no alcanza a pagar su parte. Importes SINTETICOS. */
class CierreDelCicloTest {

    private static Dinero bob(String m) {
        return Dinero.de(m, BOB);
    }

    private static Aporte aporte(UUID id, String monto, int nivel, int sorteo) {
        return new Aporte(id, bob(monto), nivel, sorteo);
    }

    @Test
    @DisplayName(
            "correcto · tres aportes de 100.00 y un incobrable de 60.00: cada uno pierde 20.00 y recupera 80.00; la suma devuelta mas el incobrable es el total aportado")
    void correcto() {
        var a = UUID.randomUUID();
        var b = UUID.randomUUID();
        var c = UUID.randomUUID();

        var cierre = CierreDelCiclo.calcular(
                List.of(aporte(a, "100.00", 1, 1), aporte(b, "100.00", 1, 2), aporte(c, "100.00", 1, 3)), bob("60.00"));

        assertThat(cierre.devoluciones()).allSatisfy(d -> {
            assertThat(d.parteDelIncobrable()).isEqualTo(bob("20.00"));
            assertThat(d.aDevolver()).isEqualTo(bob("80.00"));
        });
        assertThat(cierre.totalDevuelto().mas(cierre.incobrable())).isEqualTo(cierre.totalAportado());
    }

    @Test
    @DisplayName(
            "limite · 100.00 entre tres no es exacto: 33.34 al de mayor nivel, 33.33 a los demas, y nunca se pierde un centavo; incobrable cero devuelve todo")
    void residuo() {
        var alto = UUID.randomUUID();
        var medio = UUID.randomUUID();
        var bajo = UUID.randomUUID();

        var cierre = CierreDelCiclo.calcular(
                List.of(aporte(medio, "100.00", 2, 1), aporte(alto, "100.00", 3, 3), aporte(bajo, "100.00", 1, 2)),
                bob("100.00"));

        var partes = cierre.devoluciones().stream()
                .collect(java.util.stream.Collectors.toMap(
                        CierreDelCiclo.Devolucion::participanteId, CierreDelCiclo.Devolucion::parteDelIncobrable));
        assertThat(partes.get(alto)).isEqualTo(bob("33.34"));
        assertThat(partes.get(medio)).isEqualTo(bob("33.33"));
        assertThat(partes.get(bajo)).isEqualTo(bob("33.33"));
        assertThat(cierre.totalDevuelto()).isEqualTo(bob("200.00"));
        assertThat(cierre.totalDevuelto().mas(cierre.incobrable())).isEqualTo(cierre.totalAportado());

        var sinIncobrable = CierreDelCiclo.calcular(List.of(aporte(alto, "70.00", 1, 1)), Dinero.cero(BOB));
        assertThat(sinIncobrable.devoluciones().get(0).aDevolver()).isEqualTo(bob("70.00"));
        assertThat(CierreDelCiclo.asientoDelCastigo(Dinero.cero(BOB))).isEmpty();
    }

    @Test
    @DisplayName(
            "limite · quien aporto menos que su parte igual paga todo lo suyo y el resto lo cubren los demas (10 / 100 / 100 con incobrable 150: 0, 30 y 30)")
    void cascada() {
        var chico = UUID.randomUUID();
        var b = UUID.randomUUID();
        var c = UUID.randomUUID();

        var cierre = CierreDelCiclo.calcular(
                List.of(aporte(chico, "10.00", 1, 1), aporte(b, "100.00", 1, 2), aporte(c, "100.00", 1, 3)),
                bob("150.00"));

        var porId = cierre.devoluciones().stream()
                .collect(java.util.stream.Collectors.toMap(
                        CierreDelCiclo.Devolucion::participanteId, CierreDelCiclo.Devolucion::aDevolver));
        assertThat(porId.get(chico)).isEqualTo(bob("0.00"));
        assertThat(porId.get(b)).isEqualTo(bob("30.00"));
        assertThat(porId.get(c)).isEqualTo(bob("30.00"));
        assertThat(cierre.totalDevuelto()).isEqualTo(bob("60.00"));
        // Nadie recupera mas de lo que aporto ni menos que cero.
        assertThat(cierre.devoluciones()).allSatisfy(d -> {
            assertThat(d.aDevolver().esNegativo()).isFalse();
            assertThat(d.aDevolver().esMayorQue(d.aportado())).isFalse();
        });
    }

    @Test
    @DisplayName(
            "invalido · sin aportantes, incobrable negativo o mayor que todo lo aportado, y monedas mezcladas se rechazan")
    void invalido() {
        var a = UUID.randomUUID();
        assertThatThrownBy(() -> CierreDelCiclo.calcular(List.of(), bob("1.00")))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> CierreDelCiclo.calcular(List.of(aporte(a, "10.00", 1, 1)), bob("-1.00")))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThatThrownBy(() -> CierreDelCiclo.calcular(List.of(aporte(a, "10.00", 1, 1)), bob("10.01")))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("DECISION_REQUIRED");
        assertThatThrownBy(() -> CierreDelCiclo.calcular(
                        List.of(new Aporte(a, Dinero.de("10.00", bo.aportaya.plataforma.dominio.Moneda.USD), 1, 1)),
                        bob("1.00")))
                .isInstanceOf(ErrorDeNegocio.class);
    }
}
