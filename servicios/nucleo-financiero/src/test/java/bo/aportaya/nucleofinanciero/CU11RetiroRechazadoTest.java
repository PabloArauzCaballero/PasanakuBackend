package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-11 · los retiros que no salen: cuenta de cobro, segundo factor y bloqueo de autoridad, por HTTP y con el rol real. */
class CU11RetiroRechazadoTest extends BaseConRolReal {

    private int ordenes() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.orden_retiro WHERE cuenta_billetera_id = ?", billetera);
    }

    @ParameterizedTest(name = "{0} -> {4}")
    @CsvSource({
        "sin verificar, PENDIENTE, BOB, , AP-CU11-03",
        "rechazada, RECHAZADA, BOB, , AP-CU11-03",
        "en revision, EN_REVISION, BOB, , AP-CU11-03",
        "en espera de seguridad, VERIFICADA, BOB, FUTURO, AP-CU11-03",
        "en otra moneda, VERIFICADA, USD, , AP-CU11-04"
    })
    @DisplayName("rechaza · la cuenta de cobro no está lista: no retiene ni gasta la evidencia")
    void cuentaNoLista(String caso, String estado, String moneda, String desde, String codigo) {
        UUID destino = cuentaDeCobro(
                estado,
                moneda,
                desde == null ? null : OffsetDateTime.now().plusMinutes(1).toString());
        UUID clave = UUID.randomUUID();

        var r = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));

        assertThat(r.estado()).as(r.crudo()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo(codigo);
        assertThat(ordenes()).isZero();
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ?",
                        persona))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · en espera de seguridad dice desde cuándo se puede retirar (AP-CU11-03)")
    void diceDesdeCuando() {
        var desde = OffsetDateTime.parse("2030-01-02T14:30:00Z");
        UUID destino = cuentaDeCobro("VERIFICADA", "BOB", desde.toString());
        UUID clave = UUID.randomUUID();

        var r = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));

        assertThat(r.codigo()).isEqualTo("AP-CU11-03");
        assertThat(OffsetDateTime.parse(r.json().at("/detalle/disponibleDesde").asText()))
                .isEqualTo(desde);
    }

    @Test
    @DisplayName("rechaza · hacia una cuenta que no es la de cobro propia, o sin ninguna registrada (AP-CU11-04)")
    void cuentaAjena() {
        cuentaDeCobroLista();
        UUID ajena = UUID.randomUUID();
        UUID clave = UUID.randomUUID();
        assertThat(retirar(ajena, "100.00", clave, evidencia(ajena, "100.00", clave))
                        .codigo())
                .isEqualTo("AP-CU11-04");
        // Un instrumento viejo y verificado de la misma persona tampoco sirve: solo la cuenta de cobro.
        UUID viejo = custodia.instrumentoDestino(persona, true, true, null);
        assertThat(retirar(viejo, "100.00", clave, evidencia(viejo, "100.00", clave))
                        .codigo())
                .isEqualTo("AP-CU11-04");
        otros.contesta("/cuentas-bancarias/mia", 200, "{\"cuenta\":null}");
        assertThat(retirar(ajena, "100.00", clave, evidencia(ajena, "100.00", clave))
                        .codigo())
                .isEqualTo("AP-CU11-04");
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName("rechaza · entregas caído, lento, sin permiso o con un cuerpo incompleto: AP-CU11-18 y nada retenido")
    void entregasNoContesta() {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        String evidencia = evidencia(destino, "100.00", clave);
        otros.tarda("/cuentas-bancarias/mia", 900);
        assertThat(retirar(destino, "100.00", clave, evidencia).codigo()).isEqualTo("AP-CU11-18");
        for (int estado : new int[] {500, 503, 401, 403}) {
            otros.contesta("/cuentas-bancarias/mia", estado, "{}");
            assertThat(retirar(destino, "100.00", clave, evidencia).codigo()).isEqualTo("AP-CU11-18");
        }
        // 5.1.0 no traia moneda: sin ella no se decide.
        otros.contesta(
                "/cuentas-bancarias/mia",
                200,
                "{\"cuenta\":{\"cuentaId\":\"" + destino
                        + "\",\"numeroEnmascarado\":\"****4321\",\"estado\":\"VERIFICADA\"}}");
        assertThat(retirar(destino, "100.00", clave, evidencia).codigo()).isEqualTo("AP-CU11-18");
        assertThat(ordenes()).isZero();
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName(
            "rechaza · segundo factor en perfil local: sin evidencia AP-CU11-02; la de otro importe o inventada AP-CU11-07")
    void segundoFactorReal() {
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();
        assertThat(retirar(destino, "100.00", clave, null).codigo()).isEqualTo("AP-CU11-02");
        assertThat(retirar(destino, "900.00", clave, evidencia(destino, "100.00", clave))
                        .codigo())
                .isEqualTo("AP-CU11-07");
        assertThat(retirar(destino, "100.00", clave, "una-evidencia-inventada-cualquiera")
                        .codigo())
                .isEqualTo("AP-CU11-07");
        assertThat(ordenes()).isZero();
    }

    @Test
    @DisplayName("rechaza · con un bloqueo de autoridad vigente, aunque la persona no lo vea (AP-CU11-05)")
    void bloqueoDeAutoridad() {
        UUID autoridad = fixtura.usuario();
        transaccion.execute(t -> bloqueoCU.ejecutar(bloqueo(), operadorDe(autoridad)));
        UUID destino = cuentaDeCobroLista();
        UUID clave = UUID.randomUUID();

        var r = retirar(destino, "100.00", clave, evidencia(destino, "100.00", clave));

        assertThat(r.codigo()).as(r.crudo()).isEqualTo("AP-CU11-05");
        assertThat(ordenes()).isZero();
    }

    private bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo bloqueo() {
        return new bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo(
                billetera,
                "JUZGADO",
                "INMOVILIZACION",
                "OF-" + UUID.randomUUID().toString().substring(0, 8),
                java.util.Optional.of(EscenarioDeRetiro.bob("50.00")),
                "PARCIAL",
                "https://oficios/x.pdf",
                "a".repeat(64));
    }
}
