package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno;
import bo.aportaya.garantia.web.generado.modelo.EntradaDeclaracion;

/** Lo que el cliente declara en CU-25; el monto y los dias de mora no viajan: los afirma aportes (H3.S1.M1). */
final class MapeoDeDeclaracion {

    private MapeoDeDeclaracion() {}

    static DeclararConLaObligacionDeSuDueno.Declaracion de(EntradaDeclaracion cuerpo) {
        return new DeclararConLaObligacionDeSuDueno.Declaracion(
                cuerpo.getCodigoExpediente(),
                cuerpo.getUsuarioId(),
                cuerpo.getParticipanteId(),
                cuerpo.getGrupoId(),
                cuerpo.getPeriodoId(),
                cuerpo.getCupoId(),
                cuerpo.getObligacionId(),
                cuerpo.getTipo().getValue(),
                cuerpo.getSeveridad().getValue(),
                cuerpo.getOrigenDeteccion().getValue(),
                Boolean.TRUE.equals(cuerpo.getAfectoALaEntrega()),
                cuerpo.getTipoDeEvidencia().getValue(),
                cuerpo.getDescripcionDeLaEvidencia(),
                cuerpo.getUrlDeLaEvidencia(),
                cuerpo.getHashDeLaEvidencia());
    }
}
