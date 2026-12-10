package bo.aportaya.cumplimiento.aplicacion;

import bo.aportaya.cumplimiento.infraestructura.ReclamoIngresoRepositorio.Previo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;

/**
 * El reintento de un ingreso de reclamo (regla 91.1.4): la misma clave con el mismo contenido devuelve el recibo del
 * reclamo que ya nacio; con otro contenido es AP-CU52-08, porque la clave identifica UN pedido, no a la persona.
 */
final class IngresoRepetido {

    private IngresoRepetido() {}

    static CU52AtenderReclamo.Ingreso de(Previo previo, CU52AtenderReclamo.EntradaReclamo entrada) {
        if (!previo.categoria().equals(entrada.categoria())
                || !previo.producto().equals(entrada.producto())
                || !previo.descripcion().equals(entrada.descripcion())) {
            throw new ErrorDeNegocio(CodigoError.de(52, 8), "Esa clave de idempotencia ya se uso con otro reclamo.");
        }
        return new CU52AtenderReclamo.Ingreso(
                new CU52AtenderReclamo.SalidaReclamo(
                        previo.id(), previo.codigo(), previo.plazoRespuesta(), previo.diasHabiles(), previo.estado()),
                true);
    }
}
