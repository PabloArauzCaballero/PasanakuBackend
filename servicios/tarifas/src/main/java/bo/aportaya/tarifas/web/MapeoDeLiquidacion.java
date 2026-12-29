package bo.aportaya.tarifas.web;

import bo.aportaya.tarifas.aplicacion.CU35CerrarLiquidacion;
import bo.aportaya.tarifas.web.generado.modelo.EntradaLiquidacion;
import bo.aportaya.tarifas.web.generado.modelo.SalidaLiquidacion;
import java.math.BigDecimal;

/** CU-35 · del contrato al cierre de la liquidacion y de vuelta. */
final class MapeoDeLiquidacion {

    private MapeoDeLiquidacion() {}

    static CU35CerrarLiquidacion.EntradaLiquidacion aCerrar(String periodo, EntradaLiquidacion cuerpo) {
        return new CU35CerrarLiquidacion.EntradaLiquidacion(
                periodo,
                cuerpo.getDiasSinCerrar(),
                cuerpo.getExcepcionesAbiertas(),
                new BigDecimal(cuerpo.getSaldoDeLaCuentaDeIngresos()),
                // Opcional (contrato 1.1.0); desde 1.2.0 (P-27) elige la liquidacion de esa moneda. Fuera de las
                // monedas del mes, 400 AP-VAL-01; ausente en un mes con varias, 422 AP-CU35-06.
                cuerpo.getMoneda() == null ? null : cuerpo.getMoneda().getValue());
    }

    static SalidaLiquidacion cerrada(CU35CerrarLiquidacion.SalidaLiquidacion salida) {
        var respuesta = new SalidaLiquidacion();
        respuesta.setLiquidacionId(salida.liquidacionId());
        respuesta.setPeriodo(salida.periodo());
        respuesta.setTotalCobrado(MapeoDeTarifas.importe(salida.totalCobrado()));
        respuesta.setIngresoNeto(MapeoDeTarifas.importe(salida.ingresoNeto()));
        // Requerida y nullable: la de esta liquidacion; null solo en un mes sin movimientos o anterior a 1.1.0.
        respuesta.setMoneda(salida.moneda() == null ? null : SalidaLiquidacion.MonedaEnum.fromValue(salida.moneda()));
        respuesta.setCuadraContraMayor(salida.cuadraContraMayor());
        respuesta.setYaExistia(salida.yaExistia());
        return respuesta;
    }
}
