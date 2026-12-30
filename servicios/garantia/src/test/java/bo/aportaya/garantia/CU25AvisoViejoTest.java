package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.infraestructura.ObligacionesEnMoraPorHttp;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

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
        var inexistente = caso();
        assertThat(procesar(
                        cuota(inexistente, UUID.randomUUID()),
                        inexistente,
                        id -> ObligacionesEnMora.Resultado.noExiste()))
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
            assertThat(procesar(cuota, c, debiendo(cuota, cuota.montoPendiente(), fin)))
                    .isEqualTo(Resultado.EN_ESPERA);
            assertThat(esperaDe(cuota)).isEqualTo("PENDIENTE/GRACIA");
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

        assertThat(procesar(cuota, c, id -> ObligacionesEnMora.Resultado.sinRespuesta()))
                .isEqualTo(Resultado.EN_ESPERA);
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
    @DisplayName("reintento: un 404 que no es de aportes (ruta que falta o vacío) no da la cuota por saldada")
    void unCuatrocientosCuatroNoSaldaLaCuota() throws Exception {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        try (var aportes = new DependidoDeEnsayo()) {
            var pregunta = new ObligacionesEnMoraPorHttp(
                    RestClient.builder(),
                    aportes.urlBase(),
                    ConfiguracionDeCircuito.porOmision(),
                    CredencialDeServicio.fija("cuenta-de-garantia"));
            for (String cuerpo : new String[] {"", "{\"codigo\":\"AP-VAL-05\",\"mensaje\":\"Esa ruta no existe.\"}"}) {
                aportes.responder(404, cuerpo);
                assertThat(procesar(cuota, c, pregunta)).isEqualTo(Resultado.EN_ESPERA);
            }
            assertThat(expedientes(cuota.obligacionId())).isZero();

            aportes.responder(200, loQueSeDebe(cuota));
            assertThat(procesar(cuota, c, pregunta)).isEqualTo(Resultado.ABIERTO);
        }
        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
    }

    private static String loQueSeDebe(CuotaEnMora c) {
        return """
                {"obligacionId":"%s","grupoId":"%s","periodoId":"%s","cupoId":"%s","participanteId":"%s",
                 "saldoPendiente":"120.00","moneda":"BOB","diasMora":1,"estado":"EN_MORA","finDeGracia":"2026-01-01",
                 "pagoEnProceso":false}"""
                .formatted(c.obligacionId(), c.grupoId(), c.periodoId(), c.cupoId(), c.participanteId());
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

        assertThat(procesar(
                        vieja,
                        c,
                        debiendo(
                                vieja,
                                vieja.montoPendiente(),
                                bo.aportaya.plataforma.dominio.Reloj.delSistema()
                                        .hoy()
                                        .minusDays(6))))
                .isEqualTo(Resultado.ABIERTO);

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
