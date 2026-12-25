package bo.aportaya.entregas.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.dominio.puertos.ProveedorDeDesembolso.AvisoIlegible;
import bo.aportaya.entregas.dominio.puertos.ProveedorDeDesembolso.Tipo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** El cuerpo del aviso: sin {@code tipo} sigue siendo un pago, y una devolucion a medias no se adivina. */
class ProveedorDeDesembolsoSimuladoTest {

    private static final String ORDEN = "e2000000-0000-4000-8000-000000000005";
    private static final String DEVOLUCION =
            """
            {"eventoId":"ev","ordenId":"%s","exitoso":false,"tipo":"DEVOLUCION","referencia":"DEV",
             "codigoError":"CUENTA_CERRADA","monto":"10.00","moneda":"BOB"}"""
                    .formatted(ORDEN);

    private final ProveedorDeDesembolsoSimulado proveedor = new ProveedorDeDesembolsoSimulado("secreto-sintetico");

    @Test
    @DisplayName("sin tipo es un pago; con DEVOLUCION trae lo que volvió, su referencia y por qué")
    void distingue() throws AvisoIlegible {
        var pago = proveedor.interpretar(
                "{\"eventoId\":\"ev\",\"ordenId\":\"%s\",\"exitoso\":true,\"referencia\":\"P\",\"monto\":\"10.00\",\"moneda\":\"BOB\"}"
                        .formatted(ORDEN));
        assertThat(pago.tipo()).isEqualTo(Tipo.PAGO);

        var devolucion = proveedor.interpretar(DEVOLUCION);
        assertThat(devolucion.tipo()).isEqualTo(Tipo.DEVOLUCION);
        assertThat(devolucion.monto().toString()).isEqualTo("10.00");
        assertThat(devolucion.referencia()).isEqualTo("DEV");
        assertThat(devolucion.codigoError()).isEqualTo("CUENTA_CERRADA");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "\"referencia\":\"DEV\",",
                "\"codigoError\":\"CUENTA_CERRADA\",",
                "\"monto\":\"10.00\",",
                "\"moneda\":\"BOB\""
            })
    @DisplayName("rechaza una devolución a la que le falta la referencia, el motivo, el monto o la moneda")
    void aMedias(String campo) {
        String sinCampo = DEVOLUCION.replace(campo, "").replaceAll(",\\s*}", "}");
        assertThatThrownBy(() -> proveedor.interpretar(sinCampo)).isInstanceOf(AvisoIlegible.class);
    }

    @Test
    @DisplayName("rechaza un tipo que no conoce y una devolución que dice ser un pago exitoso")
    void contradictoria() {
        assertThatThrownBy(() -> proveedor.interpretar(DEVOLUCION.replace("\"DEVOLUCION\"", "\"REINTEGRO\"")))
                .isInstanceOf(AvisoIlegible.class);
        assertThatThrownBy(() -> proveedor.interpretar(DEVOLUCION.replace("false", "true")))
                .isInstanceOf(AvisoIlegible.class);
    }
}
