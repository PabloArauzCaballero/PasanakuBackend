package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S1.M4 · encender y apagar el pago automatico de la cuota, con el ROL REAL de la base ({@code svc_aportes}) y el DOBLE
 * declarado de {@code grupos} (regla 65): titular, ajeno (no escribe nada), y {@code grupos} que no contesta (falla cerrado).
 * Pendiente de verificar contra {@code grupos} real.
 */
class CU21PagoAutomaticoDeLaPersonaTest extends BaseDeObligacionesDelParticipante {

    private PagoAutomaticoDeLaPersona preferencia;

    @BeforeEach
    void armarPreferencia() {
        preferencia = new PagoAutomaticoDeLaPersona(
                datosDelServicio, new PagoAutomaticoRepositorio(), pertenenciaDelServicio, transaccionesDelServicio);
    }

    private int filas(UUID participante) {
        return contar(
                "SELECT count(*)::int FROM aportes.preferencia_pago_automatico WHERE participante_id = ?",
                participante);
    }

    @Test
    @DisplayName("cuadre · correcto · sin tocarla esta apagada; la titular la enciende, la lee y la apaga")
    void titularEnciendeYApaga() {
        Caso c = caso();

        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(false);
        assertThat(preferencia.fijar(c.primera().participanteId(), true, como(c.usuario())))
                .contains(true);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(true);
        assertThat(preferencia.fijar(c.primera().participanteId(), false, como(c.usuario())))
                .contains(false);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(false);
    }

    @Test
    @DisplayName("reintento · limite · repetir el mismo valor es idempotente: una sola fila por participante")
    void idempotente() {
        Caso c = caso();

        preferencia.fijar(c.primera().participanteId(), true, como(c.usuario()));
        preferencia.fijar(c.primera().participanteId(), true, como(c.usuario()));

        assertThat(filas(c.primera().participanteId())).isEqualTo(1);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(true);
    }

    @Test
    @DisplayName("rechaza encender la participacion de otra persona: vacio (404 en la web) y NO escribe ninguna fila")
    void noEnciendeLaAjena() {
        Caso c = caso();
        UUID otraPersona = fixtura.usuario();

        assertThat(preferencia.fijar(c.primera().participanteId(), true, como(otraPersona)))
                .isEqualTo(Optional.empty());
        assertThat(preferencia.ver(c.primera().participanteId(), como(otraPersona)))
                .isEmpty();
        assertThat(filas(c.primera().participanteId())).isZero();
    }

    @Test
    @DisplayName("rechaza una participacion inexistente con la misma respuesta que una ajena: vacio, sin escribir")
    void inexistente() {
        Caso c = caso();
        UUID fantasma = UUID.randomUUID();

        assertThat(preferencia.fijar(fantasma, true, como(c.usuario()))).isEmpty();
        assertThat(filas(fantasma)).isZero();
    }

    @Test
    @DisplayName("rechaza afirmar la pertenencia si grupos no contesta (AP-CU21-07): falla cerrado, no escribe")
    void gruposCaido() {
        Caso c = caso();
        grupos.caido = true;

        assertThatThrownBy(() -> preferencia.fijar(c.primera().participanteId(), true, como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-07"));
        assertThat(filas(c.primera().participanteId())).isZero();
    }
}
