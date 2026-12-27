package bo.aportaya.entregas.web;

import bo.aportaya.entregas.aplicacion.CU18ListarCuentasPorVerificar.Pagina;
import bo.aportaya.entregas.web.generado.modelo.CuentaEnCola;
import bo.aportaya.entregas.web.generado.modelo.PaginaDeCuentasPorVerificar;

/** CU-18 · la cola de cuentas destino por verificar, como la dice el contrato. */
final class ColaDeCuentas {

    private ColaDeCuentas() {}

    static PaginaDeCuentasPorVerificar respuesta(Pagina pagina) {
        var respuesta = new PaginaDeCuentasPorVerificar();
        for (var f : pagina.filas()) {
            var cuenta = new CuentaEnCola();
            cuenta.setCuentaId(f.cuentaId());
            cuenta.setEstado(CuentaEnCola.EstadoEnum.fromValue(f.estado()));
            cuenta.setEntidadFinanciera(f.entidadFinanciera());
            cuenta.setTipoCuenta(CuentaEnCola.TipoCuentaEnum.fromValue(f.tipoCuenta()));
            cuenta.setMoneda(f.moneda());
            cuenta.setNumeroEnmascarado(f.numeroEnmascarado());
            cuenta.setTitularNombre(f.titularNombre());
            cuenta.setEnEsperaDesde(f.enEsperaDesde());
            cuenta.setMotivoNoPuedeDecidir(
                    f.motivoNoPuedeDecidir() == null
                            ? null
                            : CuentaEnCola.MotivoNoPuedeDecidirEnum.fromValue(f.motivoNoPuedeDecidir()));
            respuesta.addItemsItem(cuenta);
        }
        respuesta.setProximoFecha(pagina.proximoFecha());
        respuesta.setProximoId(pagina.proximoId());
        return respuesta;
    }
}
