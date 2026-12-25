package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.infraestructura.EstadoDelParticipanteRepositorio;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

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

    @Test
    @DisplayName("rls · grupos cuenta los morosos con su identidad de servicio; un grupo al dia da cero")
    void morososDelGrupo() {
        Caso enMora = caso();
        otra(enMora, "EN_MORA", -5);
        Caso alDia = caso();
        var servicio = ComoElServicio.operador(como(fixtura.usuario()));
        var enTransaccion = new TransactionTemplate(transaccionesDelServicio);

        Integer conMora = enTransaccion.execute(
                t -> estados.morososDelGrupo(enMora.primera().grupoId(), servicio));
        Integer sinMora = enTransaccion.execute(
                t -> estados.morososDelGrupo(alDia.primera().grupoId(), servicio));

        assertThat(conMora).isEqualTo(1);
        assertThat(sinMora).isZero();
    }
}
