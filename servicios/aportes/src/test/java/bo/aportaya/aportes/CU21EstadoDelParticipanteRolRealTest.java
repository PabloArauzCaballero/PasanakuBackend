package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-093 · el estado de cuotas de una persona con {@code svc_aportes}: el propio se ve y el ajeno sale vacio (404). */
class CU21EstadoDelParticipanteRolRealTest extends BaseDeObligacionesDelParticipante {

    private ConsultarEstadoDelParticipante estados;

    @BeforeEach
    void armarEstados() {
        estados = new ConsultarEstadoDelParticipante(
                datosDelServicio, new EstadoDelParticipanteRepositorio(), pertenenciaDelServicio);
    }

    @Test
    @DisplayName("rls · la titular ve su cuota abierta con su importe y moneda")
    void elPropio() {
        Caso c = caso();

        assertThat(estados.delUsuario(c.primera().participanteId(), como(c.usuario())))
                .hasValueSatisfying(e -> {
                    assertThat(e.obligacionesAbiertas()).isEqualTo(1);
                    assertThat(e.porAportar()).isEqualByComparingTo("500.00");
                    assertThat(e.moneda()).isEqualTo("BOB");
                });
    }

    @Test
    @DisplayName("rls · otra persona no ve nada")
    void elAjeno() {
        Caso c = caso();

        assertThat(estados.delUsuario(c.primera().participanteId(), como(fixtura.usuario())))
                .isEmpty();
    }
}
