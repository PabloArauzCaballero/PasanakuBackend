package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-245 · con las cuentas cargadas y la llave como sale de fabrica: la empresa no absorbe nada, y recuperar sigue andando. */
class CU245PerdidaApagadaTest extends BaseDeRestituciones {

    @Test
    @DisplayName(
            "rechaza · asumir la perdida esta apagado aunque Contabilidad ya haya dado la cuenta; lo recuperado se registra igual")
    void apagada() {
        var r = pedirActo(pide, UUID.randomUUID(), cuerpo("ASUMIDA", "100.00", "acta-" + reverso, ""));

        assertThat(r.codigo()).isEqualTo("AP-CU245-08");
        assertThat(falta()).isEqualTo("100.00");
        var fila = laFila();
        assertThat(fila.path("sePuedeAsumir").asBoolean()).isFalse();
        assertThat(fila.path("sePuedeCobrar").asBoolean()).isTrue();
        assertThat(fila.path("actos")).isEmpty();

        hecho(cobro("RECUPERADA", "100.00", "recibo-" + reverso));
        assertThat(falta()).isEqualTo("0.00");
    }

    @Test
    @DisplayName("rechaza · lo que se pidio con la llave encendida no se autoriza una vez apagada")
    void pedidoAntesDeApagar() {
        UUID acto = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.acto_de_restitucion
                    (id, reverso_transaccion_id, tipo, monto, moneda, motivo, comprobante, clave_idempotencia, estado,
                     solicitado_por, solicitado_en)
                VALUES (?, ?, 'ASUMIDA', 100.00, 'BOB', 'La perdida la asume la empresa', ?, ?, 'SOLICITADO', ?, now())""",
                acto,
                reverso,
                "acta-" + reverso,
                acto.toString(),
                pide);

        assertThat(autorizarActo(autoriza, acto.toString()).codigo()).isEqualTo("AP-CU245-08");
        assertThat(asientosDe(acto.toString())).isZero();
        assertThat(falta()).isEqualTo("100.00");
    }
}
