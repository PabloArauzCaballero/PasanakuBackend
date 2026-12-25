package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.dominio.VigenciaDeRetencion.Motivo;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** CU-13 por HTTP con {@code svc_nucleo_financiero}: la persona no suelta nada, e inversiones solo suelta lo suyo. */
class CU13LiberacionDeInversionTest extends BaseConRolReal {

    private static final UUID INVERSIONES = UUID.randomUUID();

    private UUID retener(Motivo motivo, String referencia) {
        return transaccion
                .execute(t -> retencionCU.retener(
                        new EntradaRetencion(
                                billetera,
                                Dinero.de("300.00", Moneda.BOB),
                                motivo.name(),
                                Optional.empty(),
                                Optional.of(referencia),
                                Optional.of(UUID.randomUUID()),
                                Optional.empty()),
                        contextoDe(persona)))
                .retencionId();
    }

    private Http cerrar(UUID quien, String rol, UUID retencion, String desenlace, String... permisos) {
        return pedirComo(
                quien,
                rol,
                post("/billetera/retenciones/{retencionId}/cierre", retencion)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType("application/json")
                        .content("{\"desenlace\":\"" + desenlace + "\"}"),
                permisos);
    }

    private Http inversionesLibera(UUID retencion) {
        return cerrar(INVERSIONES, "BACKOFFICE", retencion, "LIBERADA", "SERVICIO_INVERSIONES");
    }

    private int liberaciones(UUID retencion) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE agregado_id = ? AND tipo = 'nucleo_financiero.retencion_liberada'",
                retencion);
    }

    @Test
    @DisplayName("reintento: inversiones libera lo apartado y repetirlo responde igual, sin devolver dos veces")
    void inversionesLiberaUnaVez() {
        UUID retencion = retener(Motivo.INVERSION_VOLUNTARIA, "ORDEN_INVERSION");
        assertThat(saldos(billetera)).isEqualTo("700.00/300.00");

        var primera = inversionesLibera(retencion);
        var segunda = inversionesLibera(retencion);

        assertThat(primera.estado()).as(primera.crudo()).isEqualTo(200);
        assertThat(segunda.estado()).as(segunda.crudo()).isEqualTo(200);
        assertThat(segunda.json()).isEqualTo(primera.json());
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(liberaciones(retencion)).isEqualTo(1);
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(
            value = Motivo.class,
            names = {"COMPRA_A_ALIADO"},
            mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("rechaza a la persona con cualquier retencion de su billetera, tambien la de su inversion: 403")
    void laPersonaNoSueltaNinguna(Motivo motivo) {
        UUID retencion =
                retener(motivo, motivo == Motivo.INVERSION_VOLUNTARIA ? "ORDEN_INVERSION" : "REFERENCIA_SINTETICA");
        for (String desenlace : new String[] {"LIBERADA", "EJECUTADA"}) {
            assertThat(cerrar(persona, "PARTICIPANTE", retencion, desenlace, "BILLETERA_OPERAR", "BILLETERA_VER")
                            .estado())
                    .as(desenlace)
                    .isEqualTo(403);
        }
        assertThat(saldos(billetera)).isEqualTo("700.00/300.00");
        assertThat(liberaciones(retencion)).isZero();
    }

    @ParameterizedTest(name = "{0}")
    @EnumSource(
            value = Motivo.class,
            names = {"INVERSION_VOLUNTARIA", "COMPRA_A_ALIADO"},
            mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("rechaza que inversiones suelte lo que no puso ella: AP-CU13-05 y sigue retenido")
    void inversionesSoloSueltaLoSuyo(Motivo motivo) {
        UUID ajena = retener(motivo, "ORDEN_INVERSION");
        assertThat(inversionesLibera(ajena).codigo()).isEqualTo("AP-CU13-05");
        assertThat(saldos(billetera)).isEqualTo("700.00/300.00");
    }

    @Test
    @DisplayName("rechaza liberar lo ya cobrado o ajeno a una orden, darla por ejecutada, y a otro servicio")
    void casosInvalidos() {
        UUID sinOrden = retener(Motivo.INVERSION_VOLUNTARIA, "OTRA_COSA");
        assertThat(inversionesLibera(sinOrden).codigo()).isEqualTo("AP-CU13-05");

        UUID retencion = retener(Motivo.INVERSION_VOLUNTARIA, "ORDEN_INVERSION");
        assertThat(cerrar(INVERSIONES, "BACKOFFICE", retencion, "EJECUTADA", "SERVICIO_INVERSIONES")
                        .codigo())
                .isEqualTo("AP-CU13-05");
        assertThat(cerrar(INVERSIONES, "BACKOFFICE", retencion, "LIBERADA", "SERVICIO_PUBLICIDAD")
                        .estado())
                .isEqualTo(403);
        assertThat(inversionesLibera(UUID.randomUUID()).codigo()).isEqualTo("AP-CU13-03");

        dslFixtura.execute("UPDATE nucleo_financiero.retencion_saldo SET estado = 'EJECUTADA' WHERE id = ?", retencion);
        assertThat(inversionesLibera(retencion).codigo()).as("ya cobrada").isEqualTo("AP-CU13-03");
        assertThat(liberaciones(retencion)).isZero();
    }
}
