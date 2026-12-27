package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.dominio.HechoDelErp.Tipo;
import java.util.UUID;
import org.jooq.exception.DataAccessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ALR-59 sobre la base real. Se mide por diferencia: otras pruebas dejan hechos esperando y avisos en la bandeja del ERP. */
class AlarmaHechosSinAsentarRepositorioTest extends BaseDeHechosDelErp {

    @Test
    @DisplayName(
            "un pago cuenta desde que el ERP lo avisa hasta que tiene su asiento, y dice en cual de los dos pasos esta")
    void delAvisoAlAsiento() {
        mes(1, "ABIERTO");
        String banco = logicas.remove("BANCO_PROPIO");
        UUID pago = UUID.randomUUID();
        int sinLlegar = cuenta("NO_LLEGO", "PAGO_REGISTRADO", 0);
        int esperando = cuenta("EN_ESPERA", "PAGO_REGISTRADO", 0);

        UUID evento = avisar("erp.hecho_contable", "PAGO_REGISTRADO", "PAGO_PROVEEDOR", pago);
        try {
            assertThat(cuenta("NO_LLEGO", "PAGO_REGISTRADO", 0)).isEqualTo(sinLlegar + 1);

            recibir(hecho(Tipo.PAGO_REGISTRADO, pago, enero(3), "40.00", null));
            assertThat(cuenta("NO_LLEGO", "PAGO_REGISTRADO", 0)).isEqualTo(sinLlegar);
            assertThat(cuenta("EN_ESPERA", "PAGO_REGISTRADO", 0)).isEqualTo(esperando + 1);

            logicas.put("BANCO_PROPIO", banco);
            asentar(Tipo.PAGO_REGISTRADO, pago);
            assertThat(cuenta("EN_ESPERA", "PAGO_REGISTRADO", 0)).isEqualTo(esperando);
        } finally {
            dsl.execute("DELETE FROM erp.evento_dominio WHERE id = ?", evento);
        }
    }

    @Test
    @DisplayName(
            "limite: la anulacion se cuenta aparte de su documento, y lo recien avisado no cuenta hasta que pasa el plazo")
    void anulacionYPlazo() {
        mes(1, "ABIERTO");
        UUID factura = UUID.randomUUID();
        recibir(hecho(Tipo.FACTURA_APROBADA, factura, enero(3), "40.00", null));
        asentar(Tipo.FACTURA_APROBADA, factura);
        int antes = cuenta("NO_LLEGO", "FACTURA_APROBADA (anulación)", 0);
        int conPlazo = cuenta("NO_LLEGO", "FACTURA_APROBADA (anulación)", 30);

        UUID evento = avisar("erp.hecho_contable_anulado", "FACTURA_APROBADA", "FACTURA_PROVEEDOR", factura);
        try {
            assertThat(cuenta("NO_LLEGO", "FACTURA_APROBADA (anulación)", 0)).isEqualTo(antes + 1);
            assertThat(cuenta("NO_LLEGO", "FACTURA_APROBADA (anulación)", 30)).isEqualTo(conPlazo);
            dsl.execute(
                    "UPDATE erp.evento_dominio SET ocurrido_en = now() - interval '31 minutes' WHERE id = ?", evento);
            assertThat(cuenta("NO_LLEGO", "FACTURA_APROBADA (anulación)", 30)).isEqualTo(conPlazo + 1);
        } finally {
            dsl.execute("DELETE FROM erp.evento_dominio WHERE id = ?", evento);
        }
    }

    @Test
    @DisplayName("rechaza: sin el parametro de minutos falla; un cero ahi haria callar la alarma")
    void sinMinutosFalla() {
        assertThatThrownBy(() -> dsl.fetch("SELECT * FROM aportes.fn_ops_hechos_sin_asentar(NULL)"))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("falta el parámetro de minutos");
    }

    private static UUID avisar(String tipo, String hecho, String origenTipo, UUID origen) {
        UUID evento = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO erp.evento_dominio (id, tipo, agregado, agregado_id, payload, correlation_id)
                VALUES (?, ?, 'comprobante_erp', ?, jsonb_build_object('hecho', ?::text, 'origenTipo', ?::text, 'origenId', ?::text), ?)
                """,
                evento,
                tipo,
                origen,
                hecho,
                origenTipo,
                origen.toString(),
                UUID.randomUUID());
        return evento;
    }

    private static int cuenta(String motivo, String hecho, int minutos) {
        return dsl.fetchOne(
                        "SELECT coalesce(sum(cuantos), 0)::int FROM aportes.fn_ops_hechos_sin_asentar(?) WHERE motivo = ? AND hecho = ?",
                        minutos,
                        motivo,
                        hecho)
                .get(0, Integer.class);
    }
}
