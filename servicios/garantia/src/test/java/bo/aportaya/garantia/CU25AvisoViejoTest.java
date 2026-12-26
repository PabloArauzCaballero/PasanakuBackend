package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-25 · Condicion 124: garantia puede leer un aviso de mora de hace dias. Pregunta cuanto se debe hoy antes de acusar a
 * nadie. PostgreSQL real con el rol del servicio; aportes es un doble de su puerto (regla 65).
 */
class CU25AvisoViejoTest extends BaseDeAvisoDeMora {

    @Test
    @DisplayName("rechaza abrir un expediente por una cuota que ya se pagó: el aviso era viejo, y nadie queda acusado")
    void yaSePago() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());

        assertThat(procesar(cuota, c, debiendo(cuota, Dinero.cero(Moneda.BOB)))).isEqualTo(Resultado.YA_NO_SE_DEBE);
        assertThat(procesar(cuota, c, id -> ObligacionesEnMora.Resultado.noExiste()))
                .isEqualTo(Resultado.YA_NO_SE_DEBE);

        assertThat(expedientes(cuota.obligacionId())).isZero();
        assertThat(avisos(c.usuario())).isZero();
    }

    @Test
    @DisplayName(
            "rechaza abrir mientras la gracia corre, tambien su ultimo dia: se reintenta y se abre al dia siguiente")
    void laGraciaNoTermino() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var hoy = bo.aportaya.plataforma.dominio.Reloj.delSistema().hoy();

        for (var fin : new java.time.LocalDate[] {hoy, hoy.plusDays(1)}) {
            assertThatThrownBy(() -> procesar(cuota, c, debiendo(cuota, cuota.montoPendiente(), fin)))
                    .isInstanceOf(ExpedientePorCuotaEnMora.GraciaEnCurso.class);
        }
        assertThat(expedientes(cuota.obligacionId())).isZero();
        assertThat(avisos(c.usuario())).isZero();

        assertThat(procesar(cuota, c, debiendo(cuota, cuota.montoPendiente(), hoy.minusDays(1))))
                .isEqualTo(Resultado.ABIERTO);
    }

    @Test
    @DisplayName("reintento: si aportes no contesta no se abre nada; cuando contesta, se abre por lo que falta hoy")
    void aportesNoContesta() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());

        assertThatThrownBy(() -> procesar(cuota, c, id -> ObligacionesEnMora.Resultado.sinRespuesta()))
                .isInstanceOf(ExpedientePorCuotaEnMora.DeudaSinConfirmar.class);
        assertThat(expedientes(cuota.obligacionId())).isZero();

        assertThat(procesar(cuota, c, debiendo(cuota, Dinero.de("120.00", Moneda.BOB))))
                .isEqualTo(Resultado.ABIERTO);
        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT monto_involucrado::text FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                                cuota.obligacionId())
                        .get(0, String.class))
                .isEqualTo("120.00");
    }

    @Test
    @DisplayName("rechaza anotar los días del aviso: con uno de hace cinco días, el expediente dice los de hoy")
    void losDiasDeMoraSonLosDeHoy() {
        var c = caso();
        var hoy = cuota(c, UUID.randomUUID());
        var vieja = new CuotaEnMora(
                hoy.eventoId(),
                hoy.correlationId(),
                hoy.obligacionId(),
                hoy.grupoId(),
                hoy.periodoId(),
                hoy.cupoId(),
                hoy.participanteId(),
                hoy.montoPendiente(),
                1,
                hoy.avisadaEn().minusDays(5));

        assertThat(procesar(vieja, c, seDebe(vieja))).isEqualTo(Resultado.ABIERTO);

        assertThat(dslFixtura
                        .fetchOne(
                                "SELECT dias_mora_al_detectar || '/' || dias_mora_actuales FROM garantia.registro_incumplimiento WHERE obligacion_id = ?",
                                vieja.obligacionId())
                        .get(0, String.class))
                .isEqualTo("6/6");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.evidencia_incumplimiento e
                          JOIN garantia.registro_incumplimiento r ON r.id = e.registro_id
                         WHERE r.obligacion_id = ? AND e.descripcion LIKE '%Pasaron 6 días %'""",
                        vieja.obligacionId()))
                .isEqualTo(1);
    }
}
