package bo.aportaya.entregas.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Constancia;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Impedimento;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Orden;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Pedido;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-DES-11 · que impide volver a enviar y que ordenes necesitan constancia. Sin base. */
class ReenvioDeEntregaTest {

    private static final OffsetDateTime AHORA = OffsetDateTime.parse("2027-01-01T12:00:00Z");
    private static final UUID PIDE = UUID.randomUUID();

    private static Orden orden(String estado, boolean pagoInformado, UUID aprobadoPor, Constancia constancia) {
        return new Orden(
                UUID.randomUUID(),
                estado,
                AHORA,
                UUID.randomUUID(),
                pagoInformado,
                constancia,
                null,
                aprobadoPor,
                null);
    }

    private static Orden rechazada() {
        return orden("RECHAZADA", false, null, null);
    }

    @Test
    @DisplayName("la ultima rechazada de una entrega autorizada se puede volver a enviar")
    void correcto() {
        var o = rechazada();
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(o), false, false).impedimento(o.id()))
                .isEmpty();
    }

    @Test
    @DisplayName("cada motivo para no poder, con su nombre")
    void impedimentos() {
        var vieja = rechazada();
        var viva = orden("EN_PROCESO", false, null, null);
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(vieja, viva), false, false).impedimento(vieja.id()))
                .contains(Impedimento.HAY_OTRA_ORDEN);
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(vieja, viva), false, false).impedimento(viva.id()))
                .contains(Impedimento.NO_RECHAZADA);
        var pagada = orden("RECHAZADA", true, null, null);
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(pagada, vieja), false, false).impedimento(vieja.id()))
                .contains(Impedimento.PAGO_INFORMADO);
        assertThat(new ReenvioDeEntrega("ANULADA", List.of(vieja), false, false).impedimento(vieja.id()))
                .contains(Impedimento.ENTREGA_NO_AUTORIZADA);
        var aprobada = orden("RECHAZADA", false, UUID.randomUUID(), null);
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(aprobada), false, false).impedimento(aprobada.id()))
                .contains(Impedimento.YA_ENVIADA);
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(vieja), true, false).impedimento(vieja.id()))
                .contains(Impedimento.AVISO_SIN_CONCILIAR);
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(vieja), false, true).impedimento(vieja.id()))
                .contains(Impedimento.CUENTA_RECHAZADA);
    }

    @Test
    @DisplayName("necesitan constancia las rechazadas que ningun reenvio anterior cubrio")
    void porDocumentar() {
        var cubierta = rechazada();
        var enviada = orden("RECHAZADA", false, UUID.randomUUID(), null);
        var nueva = rechazada();
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(cubierta, enviada, nueva), false, false).porDocumentar())
                .containsExactly(nueva);
        assertThat(new ReenvioDeEntrega("AUTORIZADA", List.of(cubierta, nueva), false, false).porDocumentar())
                .containsExactly(cubierta, nueva);
    }

    @Test
    @DisplayName("no aprueba quien pidio ni quien cargo una constancia")
    void quienAprueba() {
        UUID cargo = UUID.randomUUID();
        var o = orden("RECHAZADA", false, null, new Constancia("REF-1234", LocalDate.of(2027, 1, 1), cargo, AHORA));
        var r = new ReenvioDeEntrega("AUTORIZADA", List.of(o), false, false);
        var pedido = new Pedido(UUID.randomUUID(), PIDE, AHORA);
        assertThat(r.puedeAprobar(PIDE, pedido)).isFalse();
        assertThat(r.puedeAprobar(cargo, pedido)).isFalse();
        assertThat(r.puedeAprobar(UUID.randomUUID(), pedido)).isTrue();
    }

    @Test
    @DisplayName("limites de la constancia: 4 y 60 caracteres, del dia de la orden a hoy")
    void constancia() {
        var orden = LocalDate.of(2026, 12, 30);
        var hoy = LocalDate.of(2027, 1, 1);
        assertThat(ReenvioDeEntrega.constanciaValida("A123", orden, orden, hoy)).isTrue();
        assertThat(ReenvioDeEntrega.constanciaValida("A".repeat(60), hoy, orden, hoy))
                .isTrue();
        assertThat(ReenvioDeEntrega.constanciaValida("A12", hoy, orden, hoy)).isFalse();
        assertThat(ReenvioDeEntrega.constanciaValida("A".repeat(61), hoy, orden, hoy))
                .isFalse();
        assertThat(ReenvioDeEntrega.constanciaValida(null, hoy, orden, hoy)).isFalse();
        assertThat(ReenvioDeEntrega.constanciaValida("A123", null, orden, hoy)).isFalse();
        assertThat(ReenvioDeEntrega.constanciaValida("A123", orden.minusDays(1), orden, hoy))
                .isFalse();
        assertThat(ReenvioDeEntrega.constanciaValida("A123", hoy.plusDays(1), orden, hoy))
                .isFalse();
    }
}
