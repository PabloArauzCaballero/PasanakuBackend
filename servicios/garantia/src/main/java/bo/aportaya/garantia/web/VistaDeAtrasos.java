package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ConsultarAtrasosDelGrupo;
import bo.aportaya.garantia.web.generado.modelo.AtrasoDeUnaObligacion;
import bo.aportaya.garantia.web.generado.modelo.AtrasosDelGrupo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;

/**
 * H3.S7.M3 · transparencia pregunta en que quedo cada atraso del grupo para «Grupo perfecto»: del caso de uso al cuerpo
 * del contrato.
 */
final class VistaDeAtrasos {

    private VistaDeAtrasos() {}

    static AtrasosDelGrupo de(
            ObjectProvider<ConsultarAtrasosDelGrupo> atrasosDelGrupo, UUID grupoId, ContextoSesion ctx) {
        Traza.marcarCasoDeUso("CU-74", grupoId.toString());
        var respuesta = new AtrasosDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setAtrasos(atrasosDelGrupo.getObject().de(grupoId, ctx).stream()
                .map(a -> {
                    var x = new AtrasoDeUnaObligacion();
                    x.setObligacionId(a.obligacionId());
                    x.setResolucion(AtrasoDeUnaObligacion.ResolucionEnum.fromValue(
                            a.resolucion().name()));
                    return x;
                })
                .toList());
        return respuesta;
    }
}
