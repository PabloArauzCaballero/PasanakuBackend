package bo.aportaya.aportes;

import bo.aportaya.aportes.dominio.PasarelaDePagos;
import java.util.Optional;

/** Una pasarela que NO pide orden por cobro (el comportamiento de siempre): si se la llamara, la prueba falla. */
final class SinOrdenPorCobro implements PasarelaDePagos {

    @Override
    public OrdenDeCobro crearOrdenDeCobro(SolicitudDeCobro solicitud) {
        throw new AssertionError("no debia abrir una orden");
    }

    @Override
    public Optional<CobroConsultado> consultarEstado(String referenciaProveedor) {
        throw new AssertionError("no debia consultar");
    }
}
