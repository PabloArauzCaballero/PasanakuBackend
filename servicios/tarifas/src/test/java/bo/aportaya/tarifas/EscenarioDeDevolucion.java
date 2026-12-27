package bo.aportaya.tarifas;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;

/** Lo que comparten las pruebas de CU-33 (devolver comision): un devengo cobrado por Bs 18, con o sin factura. */
abstract class EscenarioDeDevolucion extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    protected Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    protected String corto() {
        return SufijoUnico.nuevo();
    }

    protected record Caso(UUID devengoId, UUID usuario, UUID conceptoId, ContextoSesion ctx) {}

    /** Un devengo cobrado por Bs 18, con su factura: el punto de partida del CU. */
    protected Caso caso(boolean conFactura) {
        UUID tarifario = fixtura.tarifarioVigente("TAR-" + corto());
        UUID hecho = fixtura.hechoGenerador("ENTREGA-" + corto());
        UUID redondeo = fixtura.politicaDeRedondeo("CENT-" + corto(), "0.01", "BANCARIO");
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                redondeo,
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                false,
                false);
        fixtura.activar(tarifario);
        UUID usuario = fixtura.usuario();
        UUID devengo = facturacion.devengoCobrado(concepto, tarifario, usuario, "18.00", "2026-08");
        if (conFactura) {
            facturacion.factura(devengo, usuario, facturacion.datosDeFacturacion(usuario), "18.00", "VALIDADA", null);
        }
        return new Caso(devengo, usuario, concepto, contextoDe(usuario));
    }
}
