package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.SalidaCotizacion;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-30 · R-TAR-23: la cotizacion es de la cuenta que la pide y del pedido que hizo. */
class CU30CotizacionAjenaTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** El escenario del CU: 0,3% con piso 10 y techo 50, sin impuestos encima. */
    private record Escenario(
            String codigoTarifario, String hecho, UUID tarifarioId, UUID conceptoId, ContextoSesion ctx) {}

    private Escenario escenario(String piso, String techo, boolean gravadoIva, boolean precioIncluyeImpuesto) {
        return escenario(piso, techo, gravadoIva, precioIncluyeImpuesto, "BENEFICIARIO_DEL_TURNO");
    }

    private Escenario escenario(
            String piso, String techo, boolean gravadoIva, boolean precioIncluyeImpuesto, String sujeto) {
        String codigoTarifario = "TAR-" + corto();
        String hechoCodigo = "ENTREGA-" + corto();
        UUID tarifario = fixtura.tarifarioVigente(codigoTarifario);
        UUID hecho = fixtura.hechoGenerador(hechoCodigo);
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        UUID cuenta = facturacion.cuentaDeIngreso();
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                cuenta,
                "COM-SERV",
                "0.0030",
                piso,
                techo,
                gravadoIva,
                precioIncluyeImpuesto,
                sujeto);
        // El tarifario se activa DESPUES de cargar sus conceptos: en uno ya vigente la
        // base los rechaza, que es R-TAR-02 haciendo su trabajo.
        fixtura.activar(tarifario);
        return new Escenario(codigoTarifario, hechoCodigo, tarifario, concepto, contextoDe(fixtura.usuario()));
    }

    private SalidaCotizacion cotizar(Escenario e, String base, String clave) {
        return transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        clave,
                        e.codigoTarifario(),
                        e.hecho(),
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        bob(base),
                        Optional.empty()),
                e.ctx()));
    }

    @Test
    @DisplayName(
            "rechaza · R-TAR-23: la clave repetida con otro importe, hecho, tarifario o grupo es AP-CU30-07, sin el filtro HTTP")
    void rechazaLaClaveDeOtroPedido() {
        var e = escenario("10.00", "50.00", false, false);
        UUID referencia = UUID.randomUUID();
        var original = new EntradaCotizacion(
                "cot-r23",
                e.codigoTarifario(),
                e.hecho(),
                "ENTREGA_FONDO",
                referencia,
                bob("6000.00"),
                Optional.empty());
        transaccion.execute(t -> cotizacionCU.cotizar(original, e.ctx()));

        for (var distinto : java.util.List.of(
                new EntradaCotizacion(
                        "cot-r23",
                        e.codigoTarifario(),
                        e.hecho(),
                        "ENTREGA_FONDO",
                        referencia,
                        bob("6000.01"),
                        Optional.empty()),
                new EntradaCotizacion(
                        "cot-r23",
                        e.codigoTarifario(),
                        "OTRO",
                        "ENTREGA_FONDO",
                        referencia,
                        bob("6000.00"),
                        Optional.empty()),
                new EntradaCotizacion(
                        "cot-r23", "OTRO", e.hecho(), "ENTREGA_FONDO", referencia, bob("6000.00"), Optional.empty()),
                new EntradaCotizacion(
                        "cot-r23",
                        e.codigoTarifario(),
                        e.hecho(),
                        "ENTREGA_FONDO",
                        referencia,
                        bob("6000.00"),
                        Optional.of(UUID.randomUUID())))) {
            assertThatThrownBy(() -> transaccion.execute(t -> cotizacionCU.cotizar(distinto, e.ctx())))
                    .isInstanceOfSatisfying(ErrorDeNegocio.class, x -> {
                        assertThat(x.codigo().valor()).isEqualTo("AP-CU30-07");
                        assertThat(x.estadoHttp()).isEqualTo(409);
                    });
        }
        assertThat(contar("SELECT count(*)::int FROM tarifas.cotizacion_comision WHERE referencia_id = ?", referencia))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · R-TAR-23: nadie acepta la cotizacion de otra cuenta, y la duena si")
    void rechazaAceptarLaAjena() {
        var e = escenario("10.00", "50.00", false, false);
        SalidaCotizacion salida = cotizar(e, "6000.00", "cot-ajena");
        var otra = contextoDe(fixtura.usuario());

        assertThatThrownBy(() -> transaccion.execute(t -> cotizacionCU.aceptar(salida.cotizacionId(), otra)))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("no existe");

        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.cotizacion_comision WHERE id = ? AND aceptada_en IS NULL",
                        salida.cotizacionId()))
                .isEqualTo(1);
        assertThat(transaccion.<Boolean>execute(t -> cotizacionCU.aceptar(salida.cotizacionId(), e.ctx())))
                .isTrue();
    }
}
