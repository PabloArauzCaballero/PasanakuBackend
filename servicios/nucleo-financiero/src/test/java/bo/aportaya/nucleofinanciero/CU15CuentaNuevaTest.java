package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Formato;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Motivo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-15 · El primer extracto de una cuenta: que dice de los dias en que todavia no existia. */
class CU15CuentaNuevaTest extends BaseDeExtracto {

    private static final String SE_ABRIO = "Apertura;la cuenta se abrió el 10/12/2026.";

    private static Persona abiertaEl(String fechaYHora) {
        var p = persona();
        dueno.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET fecha_apertura = CAST(? AS timestamptz) WHERE id = ?",
                enLaPaz(fechaYHora),
                p.cuenta());
        return p;
    }

    private static List<String> planilla(Persona p, String desde, String hasta) {
        return renglones(bajar(p, desde, hasta, Formato.CSV));
    }

    @Test
    @DisplayName("rechaza un periodo entero anterior a la apertura, y dice que dia se abrio la cuenta")
    void antesDeAbrir() {
        var p = abiertaEl("2026-12-10T09:00:00");

        for (String hasta : new String[] {"2026-11-30", "2026-12-09"}) {
            assertThatThrownBy(() -> planilla(p, "2026-11-01", hasta))
                    .hasMessage("Todavía no tenías cuenta en esas fechas. La abriste el 10/12/2026.")
                    .extracting("codigo.valor", "detalle.abiertaEl")
                    .containsExactly("AP-CU15-10", "2026-12-10");
        }
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.estado_cuenta_billetera WHERE cuenta_billetera_id = ?",
                        p.cuenta()))
                .isZero();
    }

    @Test
    @DisplayName(
            "rechaza confirmar la apertura de una cuenta ajena: responde como si no existiera; a Soporte no le dice el dia")
    void ajena() {
        var p = abiertaEl("2026-12-10T09:00:00");
        var otra = persona();
        var suya = pedido(p.cuenta(), "2026-11-01", "2026-11-30", Formato.CSV, Optional.empty(), false);
        assertThatThrownBy(() -> descarga.descargar(suya, otra.ctx()))
                .hasMessageNotContaining("10/12/2026")
                .extracting("codigo.valor")
                .isEqualTo("AP-CU15-03");

        var deSoporte = pedido(p.cuenta(), "2026-11-01", "2026-11-30", Formato.CSV, Optional.of(Motivo.RECLAMO), true);
        assertThatThrownBy(() -> descarga.descargar(deSoporte, sesion(UUID.randomUUID(), "BACKOFFICE")))
                .hasMessage("La cuenta todavía no existía en esas fechas.")
                .extracting("detalle")
                .isEqualTo(java.util.Map.of());
    }

    @Test
    @DisplayName("cuadre: el dia de la apertura ya tiene extracto, y no hace falta aclarar nada")
    void elDiaQueSeAbrio() {
        var p = abiertaEl("2026-12-10T09:00:00");
        entra(p.cuenta(), "20.00", enLaPaz("2026-12-10T09:05:00"));

        assertThat(planilla(p, "2026-12-10", "2026-12-10"))
                .contains("10/12/2026;Saldo inicial;;;;0,00", "Saldo final;20,00")
                .noneMatch(r -> r.startsWith("Apertura;"));
    }

    @Test
    @DisplayName("cuadre: un periodo que empieza antes sale completo y el documento dice que dia se abrio")
    void elPrimerExtracto() {
        var p = abiertaEl("2026-12-10T09:00:00");
        entra(p.cuenta(), "20.00", enLaPaz("2026-12-12T09:00:00"));

        assertThat(planilla(p, "2026-12-01", "2026-12-20")).contains(SE_ABRIO, "Saldo final;20,00");
        assertThat(planilla(p, "2026-12-09", "2026-12-10"))
                .contains(SE_ABRIO, "Movimientos;no hubo en este período.", "Saldo final;0,00");
    }

    @Test
    @DisplayName("cuadre: abierta a las 23:30 de La Paz es de ese dia, aunque en hora universal ya sea el siguiente")
    void horaDeBolivia() {
        var p = abiertaEl("2026-12-10T23:30:00");

        assertThat(planilla(p, "2026-12-10", "2026-12-10")).contains("Saldo final;0,00");
        assertThatThrownBy(() -> planilla(p, "2026-12-01", "2026-12-09")).hasMessageContaining("10/12/2026");
    }

    @Test
    @DisplayName("cuadre: una cuenta migrada con movimientos anteriores a su apertura no los esconde ni da otra fecha")
    void migrada() {
        var p = abiertaEl("2026-12-20T09:00:00");
        entra(p.cuenta(), "20.00", enLaPaz("2026-12-10T09:00:00"));

        assertThat(planilla(p, "2026-12-01", "2026-12-15")).contains(SE_ABRIO, "Saldo final;20,00");
    }
}
