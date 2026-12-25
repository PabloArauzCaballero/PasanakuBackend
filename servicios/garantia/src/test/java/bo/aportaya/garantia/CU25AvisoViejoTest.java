package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.ExpedientePorCuotaEnMora;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.infraestructura.ObligacionesEnMoraPorHttp;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.DependidoDeEnsayo;
import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

/**
 * CU-25 · Condicion 124: garantia puede leer un aviso de mora de hace dias. Pregunta cuanto se debe hoy antes de acusar a
 * nadie. PostgreSQL real con el rol del servicio; aportes es un doble de su puerto (regla 65).
 */
class CU25AvisoViejoTest extends BaseDeGarantia {

    private record Caso(UUID usuario, FixturaDeGarantia.Escenario escenario) {}

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    /** Aportes confirma lo mismo que dice el aviso. */
    static ObligacionesEnMora seDebe(CuotaEnMora c) {
        return debiendo(c, c.montoPendiente());
    }

    private static ObligacionesEnMora debiendo(CuotaEnMora c, Dinero saldo) {
        return id -> ObligacionesEnMora.Resultado.de(new ObligacionesEnMora.Lectura(
                id, c.grupoId(), c.periodoId(), c.cupoId(), c.participanteId(), saldo, c.diasMora()));
    }

    private Caso caso() {
        UUID usuario = fixtura.usuario();
        return new Caso(usuario, fixtura.escenario(usuario));
    }

    private static CuotaEnMora cuota(Caso c, UUID eventoId) {
        var e = c.escenario();
        return new CuotaEnMora(
                eventoId,
                UUID.randomUUID(),
                e.obligacionId(),
                e.grupoId(),
                e.periodoId(),
                e.cupoId(),
                e.participanteId(),
                Dinero.de("500.00", Moneda.BOB),
                1,
                java.time.OffsetDateTime.now(java.time.ZoneOffset.UTC));
    }

    private Resultado procesar(CuotaEnMora cuota, Caso c, ObligacionesEnMora aportes) {
        var apertura = new AperturaAutomaticaDelExpediente(new Datos(dsl), expedienteCU);
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_garantia");
            return new ExpedientePorCuotaEnMora(
                            p -> Optional.of(c.usuario()),
                            aportes,
                            apertura,
                            bo.aportaya.plataforma.dominio.Reloj.delSistema())
                    .procesar(cuota);
        });
    }

    private int expedientes(UUID obligacionId) {
        return contar(
                "SELECT count(*)::int FROM garantia.registro_incumplimiento WHERE obligacion_id = ?", obligacionId);
    }

    private int avisos(UUID usuario) {
        return contar(
                "SELECT count(*)::int FROM garantia.evento_dominio WHERE tipo = 'garantia.incumplimiento_declarado' AND payload->>'usuarioId' = ?",
                usuario.toString());
    }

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
                assertThatThrownBy(() -> procesar(cuota, c, pregunta))
                        .isInstanceOf(ExpedientePorCuotaEnMora.DeudaSinConfirmar.class);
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
                 "saldoPendiente":"120.00","moneda":"BOB","diasMora":1,"estado":"EN_MORA"}"""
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
