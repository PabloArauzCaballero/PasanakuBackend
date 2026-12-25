package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-215 · el cierre que espera, el que se vuelve a mirar y el que no cuadra. Datos sinteticos. */
class CU215CierreQueSeRetomaTest extends BaseDeReparto {

    @Test
    @DisplayName(
            "Dado un aviso que llega antes que el asiento de una entrega · Cuando se procesa · Entonces no se paga nada, Tesorería ve que espera, y se retoma solo cuando el asiento llega")
    void faltaElAsiento() {
        var a = aporte("1000.00");
        var c = new Ciclo(a, companero(a), companero(a), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        for (Aporte p : java.util.List.of(c.a(), c.b(), c.c())) {
            procesar(cobrado(p, "100.00"));
        }
        entregar(entrega(c.entregaA(), a.grupo(), "300.00", "0.00"));
        for (int i = 0; i < 2; i++) {
            procesar(cobrado(c.a(), "100.00"));
            procesar(cobrado(c.b(), "100.00"));
        }

        assertThat(repartir(aviso(c, "100.00")).pagados()).isZero();
        assertThat(reintentar(a.grupo())).isZero();
        assertThat(cierresEn(a.grupo())).containsExactly("FALTA_EL_ASIENTO_DE_UNA_ENTREGA/0.00");

        entregar(entrega(c.entregaB(), a.grupo(), "200.00", "0.00"));
        assertThat(reintentar(a.grupo())).isEqualTo(2);
        assertThat(cierresEn(a.grupo())).isEmpty();
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dada una cuota de quien se fue que se debita cuando el grupo ya se repartió · Cuando se vuelve a mirar el grupo · Entonces también se le devuelve, una sola vez")
    void cuotaTardia() {
        var c = cicloConRetiro();
        repartir(aviso(c, "100.00"));
        BigDecimal antes = saldoDelLibro(c.c().billetera());
        procesar(cobrado(c.c(), "100.00"));

        assertThat(reintentar(c.a().grupo())).isEqualTo(1);
        assertThat(reintentar(c.a().grupo())).isZero();

        assertThat(saldoDelLibro(c.c().billetera())).isEqualByComparingTo(antes);
        assertThat(saldoDelLibro(c.a().billeteraDelGrupo())).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dado un grupo terminado al que le entra plata que no es de nadie · Cuando se vuelve a mirar · Entonces Tesorería lo ve con su importe")
    void plataSinDueno() {
        var c = cicloConRetiro();
        repartir(aviso(c, "100.00"));
        procesar(cobrado(c.a(), "70.00"));

        reintentar(c.a().grupo());

        assertThat(cierresEn(c.a().grupo())).containsExactly("QUEDA_PLATA_SIN_DUENO/70.00");
    }

    private java.util.List<String> cierresEn(UUID grupo) {
        var ctx = operadorDe(fixtura.usuario());
        var vistos = new java.util.ArrayList<String>();
        Optional<UUID> desde = Optional.empty();
        do {
            var cursor = desde;
            var pagina = conRolReal(() -> consultas.cierresPorRevisar(cursor, 100, "127.0.0.1", ctx));
            pagina.items().stream()
                    .filter(x -> x.grupoId().equals(grupo))
                    .forEach(
                            x -> vistos.add(x.motivo() + "/" + x.queda().monto().setScale(2)));
            desde = pagina.proximo();
        } while (desde.isPresent());
        return vistos;
    }
}
