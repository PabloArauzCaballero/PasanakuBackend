package bo.aportaya.auditoria.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LoQueSeConservaTest {

    private static RetencionLegal.Politica politica(String entidad, int meses, String base) {
        return new RetencionLegal.Politica(entidad, meses, 0, "ARCHIVAR", base);
    }

    @Test
    @DisplayName("agrupa por lo que la persona conoce, con el plazo mas largo y solo la cita de la norma")
    void agrupa() {
        var dicho = LoQueSeConserva.de(List.of(
                politica("pago", 60, "Codigo de Comercio art. 52; nota interna"),
                politica("transaccion_billetera", 61, "Codigo de Comercio art. 52 — otra nota")));
        assertThat(dicho)
                .containsExactly(
                        new LoQueSeConserva("Tus movimientos y pagos", 6, List.of("Codigo de Comercio art. 52")));
    }

    @Test
    @DisplayName("lo que no tiene nombre propio se dice en general, al final y sin detalle: tampoco lo reservado")
    void enGeneral() {
        var dicho = LoQueSeConserva.de(List.of(
                politica("reporte_operacion_sospechosa", 240, "Norma reservada"),
                politica("algo_nuevo", 12, "Otra"),
                politica("reclamo_cliente", 180, "RNSF Libro 4")));
        assertThat(dicho).hasSize(2);
        assertThat(dicho.getFirst().que()).isEqualTo("Tus reclamos");
        assertThat(dicho.getLast().bases()).isEmpty();
        assertThat(dicho.toString())
                .doesNotContain("sospechosa")
                .doesNotContain("reservada")
                .doesNotContain("algo_nuevo");
    }

    @Test
    @DisplayName("sin politicas no inventa nada")
    void vacio() {
        assertThat(LoQueSeConserva.de(List.of())).isEmpty();
    }
}
