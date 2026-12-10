package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 / F1.L5.M14 · D21: la comision es un porcentaje unico, SIN descuentos ni exenciones (a confirmar con Pablo).
 * Desde tarifas 5.0.0 el campo no existe en el contrato (400 en la web: ver ComisionesControllerWebTest). Datos SINTETICOS.
 */
class CU30SinDescuentosTest extends BaseDeTarifas {

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    @Test
    @DisplayName(
            "rechaza · limite (F1.L5.M14): la cotizacion ya no tiene descuento; un tarifario inexistente falla por AP-CU30-02")
    void cotizacionSinDescuentoFallaPorSuPropiaRazon() {
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        // F1.L5.M14: no hay guardia de descuento (el contrato 5.0.0 ya no lo tiene): el pedido sigue su camino y falla
        // por
        // otra razon (aqui, un tarifario que no existe: AP-CU30-02).
        assertThatThrownBy(() -> transaccion.execute(t -> cotizacionCU.cotizar(
                        new EntradaCotizacion(
                                "cot-descuento-cero",
                                "NO-EXISTE",
                                "ENTREGA_FONDO",
                                "ENTREGA_FONDO",
                                UUID.randomUUID(),
                                bob("100.00"),
                                Optional.empty()),
                        ctx)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU30-02"));
    }
}
