package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * R-BIL-46 (condicion 105) · quien tiene parte en la billetera bloqueada no levanta su bloqueo. Por HTTP, con el rol REAL del
 * servicio; {@code publicidad} y {@code grupos} son dobles declarados por HTTP (regla 65), como en {@code
 * CU14BeneficiarioNoDecideTest}.
 */
class CU17BeneficiarioNoDecideTest extends BaseDeNegocioPorQr {

    private Http operador(UUID quien, MockHttpServletRequestBuilder operacion, String cuerpo, String permiso) {
        try {
            var r = mvc.perform(operacion
                            .contentType("application/json")
                            .content(cuerpo)
                            .header("Idempotency-Key", UUID.randomUUID().toString())
                            .with(Sesiones.enSesion(quien, UUID.randomUUID(), "BACKOFFICE", permiso)))
                    .andReturn()
                    .getResponse();
            return new Http(r.getStatus(), r.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private Http levanta(UUID quien, UUID bloqueo) {
        return operador(
                quien, post("/billetera/bloqueos/{id}/levantamiento", bloqueo), "", "BLOQUEO_AUTORIDAD_LEVANTAR");
    }

    private void enElGrupo(UUID grupo, UUID quien, boolean pertenece) {
        otros.contesta(
                "/grupos/" + grupo + "/personas/" + quien + "/pertenencia",
                200,
                "{\"grupoId\":\"%s\",\"usuarioId\":\"%s\",\"pertenece\":%s}".formatted(grupo, quien, pertenece));
    }

    private UUID bloqueo(UUID cuenta, UUID registra) {
        return transaccion
                .execute(t -> bloqueoCU.ejecutar(
                        new EntradaBloqueo(
                                cuenta,
                                "JUZGADO",
                                "INMOVILIZACION",
                                "OF-" + UUID.randomUUID().toString().substring(0, 8),
                                Optional.of(Dinero.de("100.00", Moneda.BOB)),
                                "PARCIAL",
                                "https://oficios/sintetico.pdf",
                                "a".repeat(64)),
                        contextoDe(registra)))
                .bloqueoId();
    }

    private UUID grupo() {
        return (UUID) dslFixtura
                .fetchOne(
                        "SELECT grupo_id FROM aportes.obligacion_aporte WHERE id = ?",
                        obligaciones.obligacionDeAporte(fixtura.usuario()))
                .get(0);
    }

    private UUID billeteraDeGrupo(UUID grupo) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, grupo_id, moneda, estado, nivel_debida_diligencia, saldo_disponible,
                     saldo_retenido, permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'GRUPO', ?, 'BOB', 'ACTIVA', 'ESTANDAR', 0, 0, false, now(), 0)""",
                id,
                "GRU-" + id.toString().substring(0, 12),
                grupo);
        return id;
    }

    @Test
    @DisplayName(
            "Dado un bloqueo vigente registrado por otra persona · Cuando el titular de la billetera intenta levantarlo · Entonces se rechaza con AP-CU17-07 y el saldo sigue retenido")
    void elTitularNoLevantaSuBloqueo() {
        UUID bloqueo = bloqueo(billetera, fixtura.usuario());

        assertThat(levanta(persona, bloqueo).codigo()).isEqualTo("AP-CU17-07");
        assertThat(saldos(billetera)).isEqualTo("900.00/100.00");

        assertThat(levanta(fixtura.usuario(), bloqueo).estado()).isEqualTo(200);
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName("rechaza la base al titular que levanta su bloqueo, sea quien sea el que escribe (R-BIL-46)")
    void laBaseTambien() {
        UUID bloqueo = bloqueo(billetera, fixtura.usuario());

        assertThat(rechazaLaBase(
                        "UPDATE nucleo_financiero.bloqueo_saldo SET estado = 'LEVANTADO', levantada_por = '%s', levantado_en = now() WHERE id = '%s'"
                                .formatted(persona, bloqueo)))
                .contains("R-BIL-46");
    }

    @Test
    @DisplayName(
            "rechaza · un miembro del negocio no levanta el bloqueo de su billetera; sin saberlo, tampoco se levanta")
    void elMiembroDelNegocioNoLevanta() {
        pagar(persona, billetera, qr("200.00"), "200.00", UUID.randomUUID());
        UUID bloqueo = bloqueo(cuentaDelNegocio(), fixtura.usuario());
        UUID ajena = fixtura.usuario();

        assertThat(levanta(cajero, bloqueo).codigo()).isEqualTo("AP-CU17-07");
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + ajena, 500, "{}");
        assertThat(levanta(ajena, bloqueo).codigo()).isEqualTo("AP-CU17-08");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("100.00/100.00");

        otros.contesta("/socios/interno/" + negocio + "/representantes/" + ajena, 404, "{\"codigo\":\"AP-VAL-05\"}");
        assertThat(levanta(ajena, bloqueo).estado()).isEqualTo(200);
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("200.00/0.00");
    }

    @Test
    @DisplayName(
            "rechaza · un integrante del grupo no levanta el bloqueo de la billetera del grupo; sin saberlo, tampoco")
    void elIntegranteDelGrupoNoLevanta() {
        UUID grupo = grupo();
        UUID cuenta = billeteraDeGrupo(grupo);
        dslFixtura.execute(
                """
                UPDATE nucleo_financiero.cuenta_billetera SET politica_billetera_id =
                    (SELECT politica_billetera_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?) WHERE id = ?""",
                billetera,
                cuenta);
        fixtura.acreditar(cuenta, new java.math.BigDecimal("300.00"));
        UUID bloqueo = bloqueo(cuenta, fixtura.usuario());
        UUID integrante = fixtura.usuario();
        UUID ajena = fixtura.usuario();
        enElGrupo(grupo, integrante, true);

        assertThat(levanta(integrante, bloqueo).codigo()).isEqualTo("AP-CU17-07");
        assertThat(levanta(ajena, bloqueo).codigo()).isEqualTo("AP-CU17-08");
        assertThat(saldos(cuenta)).isEqualTo("200.00/100.00");

        enElGrupo(grupo, ajena, false);
        assertThat(levanta(ajena, bloqueo).estado()).isEqualTo(200);
    }
}
