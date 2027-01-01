package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-28 · R-DES-12 · con el rol del servicio nadie reescribe lo que firmo otra persona, y lo aprobado no cambia. */
class CU28ReenvioFirmasTest extends BaseDeReenvio {

    private void comoElServicio(ContextoSesion quien, String sql, Object... parametros) {
        transaccion.execute(t -> new Datos(dsl).conContexto(quien, d -> d.execute(sql, parametros)));
    }

    private static final String FIRMAS =
            """
            SELECT concat_ws('|', constancia_referencia, constancia_fecha, constancia_cargada_por, constancia_cargada_en,
                   reenvio_pedido, reenvio_pedido_por, reenvio_pedido_en, reenvio_aprobado_por, reenvio_aprobado_en,
                   reenvio_orden)
              FROM entregas.orden_desembolso WHERE id = ?""";

    @Test
    @DisplayName(
            "Dado un pedido de reenvío · Cuando quien lo hizo le pone otra firma en la base para aprobarlo · Entonces la base lo rechaza con R-DES-12")
    void nadieFirmaPorOtro() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        pedido(vieja.ordenId());
        String antes = valor(FIRMAS, vieja.ordenId());
        UUID otra = deOperador().usuarioId();

        for (String cambio : List.of(
                "UPDATE entregas.orden_desembolso SET reenvio_pedido_por = ? WHERE id = ?",
                "UPDATE entregas.orden_desembolso SET constancia_cargada_por = ? WHERE id = ?",
                "UPDATE entregas.orden_desembolso SET constancia_referencia = 'OTRA-REFERENCIA-1', constancia_cargada_por = ? WHERE id = ?",
                "UPDATE entregas.orden_desembolso SET reenvio_pedido_por = NULL, reenvio_pedido = NULL, reenvio_pedido_en = NULL, constancia_cargada_por = ? WHERE id = ?")) {
            assertThatThrownBy(() -> comoElServicio(pide, cambio, otra, vieja.ordenId()))
                    .hasStackTraceContaining("R-DES-12");
        }
        assertThat(valor(FIRMAS, vieja.ordenId())).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado un reenvío aprobado · Cuando se intenta borrar la aprobación o cambiar la constancia · Entonces la base lo rechaza con R-DES-12")
    void loAprobadoNoCambia() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        aprobar(vieja.ordenId(), pedido(vieja.ordenId()), aprueba);
        String antes = valor(FIRMAS, vieja.ordenId());

        for (String cambio : List.of(
                "UPDATE entregas.orden_desembolso SET reenvio_aprobado_por = NULL, reenvio_aprobado_en = NULL, reenvio_orden = NULL WHERE id = ?",
                "UPDATE entregas.orden_desembolso SET constancia_referencia = 'OTRA-REFERENCIA-2' WHERE id = ?",
                "UPDATE entregas.orden_desembolso SET constancia_fecha = constancia_fecha - 1 WHERE id = ?")) {
            assertThatThrownBy(() -> comoElServicio(aprueba, cambio, vieja.ordenId()))
                    .hasStackTraceContaining("R-DES-12");
            assertThat(rechazaLaBase(cambio, vieja.ordenId())).contains("R-DES-12");
        }
        assertThat(valor(FIRMAS, vieja.ordenId())).isEqualTo(antes);
    }

    @Test
    @DisplayName(
            "Dado un pedido de reenvío · Cuando se cambia la constancia en la base antes de aprobar · Entonces ese pedido ya no se puede aprobar ni reponer")
    void cambiarLaConstanciaExigePedirDeNuevo() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID pedido = pedido(vieja.ordenId());

        comoElServicio(
                pide,
                "UPDATE entregas.orden_desembolso SET constancia_referencia = 'OTRA-REFERENCIA-3' WHERE id = ?",
                vieja.ordenId());

        assertThat(codigoDe(() -> aprobar(vieja.ordenId(), pedido, aprueba))).isEqualTo("AP-CU28-34");
        // Quien lo pidio intenta reponer el mismo numero: la base le pone otro.
        comoElServicio(
                pide,
                """
                UPDATE entregas.orden_desembolso SET reenvio_pedido = ?::uuid, reenvio_pedido_por = ?::uuid,
                       reenvio_pedido_en = now() WHERE id = ?""",
                pedido,
                pide.usuarioId(),
                vieja.ordenId());
        assertThat(codigoDe(() -> aprobar(vieja.ordenId(), pedido, aprueba))).isEqualTo("AP-CU28-34");
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un pedido sin aprobar · Cuando otra persona lo vuelve a pedir · Entonces queda entero a su nombre y la primera lo puede aprobar")
    void sinAprobarSeReemplazaEntero() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        pedido(vieja.ordenId());
        ContextoSesion segunda = deOperador();

        UUID nuevo = encendido()
                .pedir(vieja.ordenId(), constancia(vieja.ordenId()), IP, segunda)
                .pedido()
                .id();

        assertThat(valor(
                        """
                        SELECT concat_ws('|', constancia_cargada_por, reenvio_pedido_por)
                          FROM entregas.orden_desembolso WHERE id = ?""",
                        vieja.ordenId()))
                .isEqualTo(segunda.usuarioId() + "|" + segunda.usuarioId());
        aprobar(vieja.ordenId(), nuevo, pide);
        assertThat(ordenes(c.entregaId())).isEqualTo(2);
    }
}
