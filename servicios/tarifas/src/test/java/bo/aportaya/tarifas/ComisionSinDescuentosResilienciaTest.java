package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaDevengo;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S8.M3 · La comision es un porcentaje unico sobre la cuota: sin descuentos, promociones ni
 * exenciones. Se rechaza antes de escribir, y lo que no es descuento sigue su camino.
 */
class ComisionSinDescuentosResilienciaTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private record Caso(String codigoTarifario, String hecho, UUID tarifarioId, ContextoSesion ctx, UUID usuario) {}

    private Caso caso() {
        String codigoTarifario = "TAR-" + corto();
        String hechoCodigo = "ENTREGA-" + corto();
        UUID tarifario = fixtura.tarifarioVigente(codigoTarifario);
        UUID hecho = fixtura.hechoGenerador(hechoCodigo);
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                "10.00",
                "50.00",
                false,
                false);
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        return new Caso(codigoTarifario, hechoCodigo, tarifario, contextoDe(usuario), usuario);
    }

    private EntradaCotizacion cotizacion(Caso c, String clave) {
        return new EntradaCotizacion(
                clave,
                c.codigoTarifario(),
                c.hecho(),
                "ENTREGA_FONDO",
                UUID.randomUUID(),
                bob("6000.00"),
                Optional.empty());
    }

    private EntradaDevengo devengo(Caso c, UUID cotizacionId, String clave) {
        return new EntradaDevengo(
                clave,
                cotizacionId,
                c.tarifarioId(),
                "ENTREGA_FONDO",
                UUID.randomUUID(),
                c.usuario(),
                Optional.empty());
    }

    @Test
    @DisplayName("correcto: se cotiza el porcentaje unico y se devenga entera, sin linea de descuento ni segmento")
    void sinDescuentoSeCobraEntera() {
        Caso c = caso();
        var cot = transaccion.execute(t -> cotizacionCU.cotizar(cotizacion(c, "cot-" + corto()), c.ctx()));
        assertThat(cot.montoComision()).isEqualByComparingTo(bob("18.00"));
        assertThat(cot.desglose()).noneMatch(l -> "DESCUENTO".equals(l.concepto()) || "SEGMENTO".equals(l.concepto()));

        var dev =
                transaccion.execute(t -> devengoCU.devengar(devengo(c, cot.cotizacionId(), "dev-" + corto()), c.ctx()));
        assertThat(dev.estado()).isEqualTo("DEVENGADO");
        assertThat(dev.montoTotal()).isEqualByComparingTo(bob("18.00"));
        // EXPANDIR (F1.L5.M14): la columna ya no se escribe; queda en su DEFAULT 0 hasta que CONTRAER_L5M14 la quite.
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.devengo_comision WHERE id = ? AND monto_descuento = 0",
                        dev.devengoId()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("limite: el techo manda sobre la base grande y nada lo rebaja (porcentaje unico con piso y techo)")
    void techoYPisoSonLosUnicosLimites() {
        Caso c = caso();
        var grande = transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        "cot-" + corto(),
                        c.codigoTarifario(),
                        c.hecho(),
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        bob("100000.00"),
                        Optional.empty()),
                c.ctx()));
        assertThat(grande.montoComision()).isEqualByComparingTo(bob("50.00"));
        var chica = transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        "cot-" + corto(),
                        c.codigoTarifario(),
                        c.hecho(),
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        bob("100.00"),
                        Optional.empty()),
                c.ctx()));
        assertThat(chica.montoComision()).isEqualByComparingTo(bob("10.00"));
    }

    @Test
    @DisplayName(
            "invalido: la misma clave con otro importe devuelve la cotizacion previa y no abre otra (idempotencia)")
    void claveRepetidaNoDuplica() {
        Caso c = caso();
        UUID referencia = UUID.randomUUID();
        String clave = "cot-" + corto();
        var primera = transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        clave,
                        c.codigoTarifario(),
                        c.hecho(),
                        "ENTREGA_FONDO",
                        referencia,
                        bob("6000.00"),
                        Optional.empty()),
                c.ctx()));
        int antes = contar("SELECT count(*)::int FROM tarifas.cotizacion_comision");
        var segunda = transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        clave,
                        c.codigoTarifario(),
                        c.hecho(),
                        "ENTREGA_FONDO",
                        referencia,
                        bob("6000.00"),
                        Optional.empty()),
                c.ctx()));
        assertThat(segunda.cotizacionId()).isEqualTo(primera.cotizacionId());
        assertThat(segunda.esNueva()).isFalse();
        assertThat(contar("SELECT count(*)::int FROM tarifas.cotizacion_comision"))
                .isEqualTo(antes);
    }
}
