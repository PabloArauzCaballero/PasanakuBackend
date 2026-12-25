package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.ConfirmacionDePago;
import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
import bo.aportaya.aportes.infraestructura.DatosAjenosNoDisponibles;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Instant;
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

    private static final Optional<ConfirmacionDePago.Presentada> CONFIRMADA =
            Optional.of(new ConfirmacionDePago.Presentada(UUID.randomUUID(), "vale"));

    private PagoAutomaticoDeLaPersona preferencia;

    /** Lo que dice la evidencia: cuando confirmo la persona. La firma se prueba en {@link CU21CuotaConfirmadaTest}. */
    private Instant confirmadoEn = Instant.now().plusSeconds(60);

    private Optional<Instant> recuperada = Optional.empty();

    @BeforeEach
    void armarPreferencia() {
        preferencia = preferencia(CONECTADO);
    }

    private PagoAutomaticoDeLaPersona preferencia(DatosAjenosDelPagoAutomatico ajenos) {
        return new PagoAutomaticoDeLaPersona(
                datosDelServicio,
                new PagoAutomaticoRepositorio(),
                pertenenciaDelServicio,
                ajenos,
                transaccionesDelServicio,
                new ConfirmacionDePago(
                        (usuario, evidencia, acto) -> "vale".equals(evidencia)
                                ? Optional.of(new bo.aportaya.aportes.dominio.SegundoFactorDePago.Confirmacion(
                                        confirmadoEn, recuperada))
                                : Optional.empty(),
                        true,
                        new SimpleMeterRegistry()));
    }

    /** Doble: del otro lado hay alguien. Encender no le pregunta nada mas. */
    private static final DatosAjenosDelPagoAutomatico CONECTADO = new DatosAjenosDelPagoAutomatico() {
        @Override
        public boolean conectado() {
            return true;
        }

        @Override
        public Optional<Titular> titular(UUID participanteId, UUID periodoId) {
            throw new AssertionError("encender no le pregunta nada a grupos");
        }
    };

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
        assertThat(preferencia.fijar(c.primera().participanteId(), true, CONFIRMADA, como(c.usuario())))
                .contains(true);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(true);
        assertThat(preferencia.fijar(c.primera().participanteId(), false, Optional.empty(), como(c.usuario())))
                .contains(false);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(false);
    }

    @Test
    @DisplayName("reintento · limite · repetir el mismo valor es idempotente: una sola fila por participante")
    void idempotente() {
        Caso c = caso();

        preferencia.fijar(c.primera().participanteId(), true, CONFIRMADA, como(c.usuario()));
        preferencia.fijar(c.primera().participanteId(), true, CONFIRMADA, como(c.usuario()));

        assertThat(filas(c.primera().participanteId())).isEqualTo(1);
        assertThat(preferencia.ver(c.primera().participanteId(), como(c.usuario())))
                .contains(true);
    }

    @Test
    @DisplayName("rechaza encender la participacion de otra persona: vacio (404 en la web) y NO escribe ninguna fila")
    void noEnciendeLaAjena() {
        Caso c = caso();
        UUID otraPersona = fixtura.usuario();

        assertThat(preferencia.fijar(c.primera().participanteId(), true, CONFIRMADA, como(otraPersona)))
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

        assertThat(preferencia.fijar(fantasma, true, CONFIRMADA, como(c.usuario())))
                .isEmpty();
        assertThat(filas(fantasma)).isZero();
    }

    @Test
    @DisplayName("rechaza afirmar la pertenencia si grupos no contesta (AP-CU21-07): falla cerrado, no escribe")
    void gruposCaido() {
        Caso c = caso();
        grupos.caido = true;

        assertThatThrownBy(() -> preferencia.fijar(c.primera().participanteId(), true, CONFIRMADA, como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-07"));
        assertThat(filas(c.primera().participanteId())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza encender sin confirmar (AP-CU21-13) o con una confirmacion que no vale (AP-CU21-14); apagar no la pide")
    void encenderPideConfirmar() {
        Caso c = caso();
        UUID mia = c.primera().participanteId();
        var mala = Optional.of(new ConfirmacionDePago.Presentada(UUID.randomUUID(), "otra-cosa"));

        assertThatThrownBy(() -> preferencia.fijar(mia, true, Optional.empty(), como(c.usuario())))
                .hasMessageContaining("segundo factor");
        assertThatThrownBy(() -> preferencia.fijar(mia, true, mala, como(c.usuario())))
                .hasMessageContaining("no vale");
        assertThat(filas(mia)).isZero();

        preferencia.fijar(mia, true, CONFIRMADA, como(c.usuario()));
        assertThat(preferencia.fijar(mia, true, Optional.empty(), como(c.usuario())))
                .as("ya estaba encendido")
                .contains(true);
        assertThat(preferencia.fijar(mia, false, Optional.empty(), como(c.usuario())))
                .contains(false);
    }

    @Test
    @DisplayName("rechaza volver a encenderlo con la confirmacion que se uso antes de apagarlo (AP-CU21-14)")
    void laViejaNoLoVuelveAEncender() {
        Caso c = caso();
        UUID mia = c.primera().participanteId();
        confirmadoEn = Instant.now().minusSeconds(5);
        preferencia.fijar(mia, true, CONFIRMADA, como(c.usuario()));
        preferencia.fijar(mia, false, Optional.empty(), como(c.usuario()));

        assertThatThrownBy(() -> preferencia.fijar(mia, true, CONFIRMADA, como(c.usuario())))
                .hasMessageContaining("no vale");
        assertThat(preferencia.ver(mia, como(c.usuario()))).contains(false);

        confirmadoEn = Instant.now().plusSeconds(60);
        assertThat(preferencia.fijar(mia, true, CONFIRMADA, como(c.usuario()))).contains(true);
    }

    @Test
    @DisplayName("rechaza encenderlo mientras no este conectado (AP-CU21-16), sin escribir; apagarlo se puede siempre")
    void sinConectarNoSeEnciende() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        preferencia.fijar(participante, true, CONFIRMADA, como(c.usuario()));
        var hoy = preferencia(new DatosAjenosNoDisponibles());

        assertThat(hoy.disponible()).isFalse();
        assertThat(hoy.fijar(participante, false, Optional.empty(), como(c.usuario())))
                .contains(false);
        assertThatThrownBy(() -> hoy.fijar(participante, true, CONFIRMADA, como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no se cobra sola")
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-16"));
        assertThat(hoy.ver(participante, como(c.usuario()))).contains(false);

        // La ajena sale igual que siempre: el rechazo no confirma que la participacion existe.
        assertThat(hoy.fijar(participante, true, CONFIRMADA, como(fixtura.usuario())))
                .isEmpty();
    }

    @Test
    @DisplayName(
            "rechaza heredarlo: si la participacion cambia de manos, la persona nueva lo ve apagado y tiene que confirmarlo")
    void noSeHereda() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        preferencia.fijar(participante, true, CONFIRMADA, como(c.usuario()));
        UUID nueva = fixtura.usuario();
        grupos.duenoDe.put(participante, nueva);

        assertThat(preferencia.ver(participante, como(nueva))).contains(false);
        assertThatThrownBy(() -> preferencia.fijar(participante, true, Optional.empty(), como(nueva)))
                .hasMessageContaining("segundo factor");
    }

    @Test
    @DisplayName(
            "rechaza encenderlo en la espera tras recuperar la clave (AP-CU21-14); el que ya estaba, sigue y se apaga")
    void enLaEsperaSoloSeApaga() {
        Caso c = caso();
        UUID mia = c.primera().participanteId();
        preferencia.fijar(mia, true, CONFIRMADA, como(c.usuario()));

        recuperada = Optional.of(Instant.now().minusSeconds(60));

        assertThat(preferencia.ver(mia, como(c.usuario())))
                .as("sigue encendido")
                .contains(true);
        assertThat(preferencia.fijar(mia, false, Optional.empty(), como(c.usuario())))
                .contains(false);
        confirmadoEn = Instant.now().plusSeconds(60);
        assertThatThrownBy(() -> preferencia.fijar(mia, true, CONFIRMADA, como(c.usuario())))
                .hasMessageContaining("no vale");
        assertThat(preferencia.ver(mia, como(c.usuario()))).contains(false);
    }
}
