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

    private EntradaCotizacion cotizacion(Caso c, String clave, Optional<Dinero> descuento) {
        return new EntradaCotizacion(
                clave,
                c.codigoTarifario(),
                c.hecho(),
                "ENTREGA_FONDO",
                UUID.randomUUID(),
                bob("6000.00"),
                Optional.empty(),
                descuento,
                Optional.empty());
    }

    private EntradaDevengo devengo(Caso c, UUID cotizacionId, String clave, Dinero descuento, boolean exento) {
        return new EntradaDevengo(
                clave,
                cotizacionId,
                c.tarifarioId(),
                "ENTREGA_FONDO",
                UUID.randomUUID(),
                c.usuario(),
                Optional.empty(),
                descuento,
                exento);
    }

    @Test
    @DisplayName("correcto: sin descuento se cotiza el porcentaje unico y se devenga entera, con su linea aparte")
    void sinDescuentoSeCobraEntera() {
        Caso c = caso();
        var cot = transaccion.execute(
                t -> cotizacionCU.cotizar(cotizacion(c, "cot-" + corto(), Optional.of(bob("0.00"))), c.ctx()));
        assertThat(cot.montoComision()).isEqualByComparingTo(bob("18.00"));
        assertThat(cot.desglose()).noneMatch(l -> "DESCUENTO".equals(l.concepto()));

        var dev = transaccion.execute(
                t -> devengoCU.devengar(devengo(c, cot.cotizacionId(), "dev-" + corto(), bob("0.00"), false), c.ctx()));
        assertThat(dev.estado()).isEqualTo("DEVENGADO");
        assertThat(dev.montoTotal()).isEqualByComparingTo(bob("18.00"));
    }

    @Test
    @DisplayName(
            "limite: un descuento ad hoc de un centavo (sin segmento) ya se rechaza en la cotizacion, y no deja cotizacion escrita")
    void descuentoMinimoSeRechazaAlCotizar() {
        Caso c = caso();
        int antes = contar("SELECT count(*)::int FROM tarifas.cotizacion_comision");

        assertThatThrownBy(() -> transaccion.execute(
                        t -> cotizacionCU.cotizar(cotizacion(c, "cot-" + corto(), Optional.of(bob("0.01"))), c.ctx())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no admite descuentos");
        assertThat(contar("SELECT count(*)::int FROM tarifas.cotizacion_comision"))
                .isEqualTo(antes);
    }

    @Test
    @DisplayName("invalido: devengar con descuento o con exencion total se rechaza y no escribe devengo")
    void devengarConDescuentoOExencionSeRechaza() {
        Caso c = caso();
        var cot = transaccion.execute(
                t -> cotizacionCU.cotizar(cotizacion(c, "cot-" + corto(), Optional.empty()), c.ctx()));
        int antes = contar("SELECT count(*)::int FROM tarifas.devengo_comision");

        assertThatThrownBy(() -> transaccion.execute(t -> devengoCU.devengar(
                        devengo(c, cot.cotizacionId(), "dev-" + corto(), bob("3.00"), false), c.ctx())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no admite descuentos");
        assertThatThrownBy(() -> transaccion.execute(t -> devengoCU.devengar(
                        devengo(c, cot.cotizacionId(), "dev-" + corto(), bob("0.00"), true), c.ctx())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no admite descuentos");
        assertThat(contar("SELECT count(*)::int FROM tarifas.devengo_comision")).isEqualTo(antes);
    }
}
