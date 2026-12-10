package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaDevengo;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 · D21: la comision es un porcentaje unico, SIN descuentos ni exenciones (a confirmar con Pablo). Se
 * rechaza antes de leer o escribir nada: ninguna cotizacion ni devengo nace con rebaja. Datos SINTETICOS.
 */
class CU30SinDescuentosTest extends BaseDeTarifas {

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private static String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    @Test
    @DisplayName("rechaza una cotizacion con descuento (AP-CU30-06) y no guarda cotizacion")
    void rechazaCotizarConDescuento() {
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        int antes = contar("SELECT count(*)::int FROM tarifas.cotizacion_comision");

        assertThatThrownBy(() -> transaccion.execute(t -> cotizacionCU.cotizar(
                        new EntradaCotizacion(
                                "cot-con-descuento",
                                "CUALQUIERA",
                                "ENTREGA_FONDO",
                                "ENTREGA_FONDO",
                                UUID.randomUUID(),
                                bob("100.00"),
                                Optional.empty(),
                                Optional.of(bob("5.00")),
                                Optional.empty()),
                        ctx)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU30-06"));

        assertThat(contar("SELECT count(*)::int FROM tarifas.cotizacion_comision"))
                .isEqualTo(antes);
    }

    @Test
    @DisplayName("rechaza devengar con descuento o con exencion total (AP-CU31-05) y no devenga")
    void rechazaDevengarConDescuentoOExencion() {
        ContextoSesion ctx = contextoDe(fixtura.usuario());
        int antes = contar("SELECT count(*)::int FROM tarifas.devengo_comision");

        for (var variante : new Object[][] {{bob("5.00"), false}, {bob("0.00"), true}}) {
            assertThatThrownBy(() -> transaccion.execute(t -> devengoCU.devengar(
                            new EntradaDevengo(
                                    "dev-" + UUID.randomUUID(),
                                    UUID.randomUUID(),
                                    UUID.randomUUID(),
                                    "ENTREGA_FONDO",
                                    UUID.randomUUID(),
                                    UUID.randomUUID(),
                                    Optional.empty(),
                                    (Dinero) variante[0],
                                    (boolean) variante[1]),
                            ctx)))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU31-05"));
        }

        assertThat(contar("SELECT count(*)::int FROM tarifas.devengo_comision")).isEqualTo(antes);
    }

    @Test
    @DisplayName("rechaza solo lo que rebaja: un descuento en cero no es un descuento (limite)")
    void descuentoEnCeroNoSeRechazaPorDescuento() {
        ContextoSesion ctx = contextoDe(fixtura.usuario());

        // Con descuento cero la guardia no actua: el pedido sigue su camino y falla, si falla, por otra razon
        // (aqui, un tarifario que no existe: AP-CU30-02), nunca por AP-CU30-06.
        assertThatThrownBy(() -> transaccion.execute(t -> cotizacionCU.cotizar(
                        new EntradaCotizacion(
                                "cot-descuento-cero",
                                "NO-EXISTE",
                                "ENTREGA_FONDO",
                                "ENTREGA_FONDO",
                                UUID.randomUUID(),
                                bob("100.00"),
                                Optional.empty(),
                                Optional.of(bob("0.00")),
                                Optional.empty()),
                        ctx)))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU30-02"));
    }
}
