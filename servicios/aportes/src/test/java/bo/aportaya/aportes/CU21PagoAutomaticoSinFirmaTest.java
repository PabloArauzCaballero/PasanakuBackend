package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.DatosAjenosDelPagoAutomatico;
import bo.aportaya.aportes.aplicacion.PagoAutomaticoDeLaPersona;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.PagoAutomaticoRepositorio;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-21 · encender el pago automatico autoriza un debito: quien todavia no firmo no puede. */
class CU21PagoAutomaticoSinFirmaTest extends BaseDeObligacionesDelParticipante {

    @Test
    @DisplayName("rechaza · quien todavia no firmo no lo enciende (AP-CU21-16) y no se escribe nada; apagar se puede")
    void sinFirmarNoSeEnciende() {
        Caso c = caso();
        UUID participante = c.primera().participanteId();
        var sinFirma = preferencia(titularQueContesta(Optional.of(DatosAjenosDelPagoAutomatico.Titular.NADIE)));

        assertThatThrownBy(() -> sinFirma.fijar(participante, true, como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("firmar")
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-16"));
        assertThat(filas(participante)).isZero();
        assertThat(sinFirma.fijar(participante, false, como(c.usuario()))).contains(false);
    }

    @Test
    @DisplayName("rechaza · si grupos no contesta si firmo, no se enciende (AP-CU21-07)")
    void sinSaberSiFirmo() {
        Caso c = caso();
        var mudo = preferencia(titularQueContesta(Optional.empty()));

        assertThatThrownBy(() -> mudo.fijar(c.primera().participanteId(), true, como(c.usuario())))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU21-07"));
        assertThat(filas(c.primera().participanteId())).isZero();
    }

    private static DatosAjenosDelPagoAutomatico titularQueContesta(
            Optional<DatosAjenosDelPagoAutomatico.Titular> respuesta) {
        return new DatosAjenosDelPagoAutomatico() {
            @Override
            public boolean conectado() {
                return true;
            }

            @Override
            public Optional<Titular> titular(UUID participanteId, UUID periodoId) {
                return respuesta;
            }
        };
    }

    private PagoAutomaticoDeLaPersona preferencia(DatosAjenosDelPagoAutomatico ajenos) {
        return new PagoAutomaticoDeLaPersona(
                datosDelServicio,
                new PagoAutomaticoRepositorio(),
                pertenenciaDelServicio,
                ajenos,
                new Outbox("aportes"),
                new AuditoriaRepositorio(),
                Reloj.delSistema(),
                transaccionesDelServicio);
    }

    private int filas(UUID participante) {
        return contar(
                "SELECT count(*)::int FROM aportes.preferencia_pago_automatico WHERE participante_id = ?",
                participante);
    }
}
