package bo.aportaya.transparencia.web;

import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.transparencia.aplicacion.ConsultarDistribucionPorEtapa;
import bo.aportaya.transparencia.aplicacion.ConsultarResumenDeCierreDeGrupo;
import bo.aportaya.transparencia.web.generado.modelo.ConteoPorTipoDeHecho;
import bo.aportaya.transparencia.web.generado.modelo.DistribucionDeEtapa;
import bo.aportaya.transparencia.web.generado.modelo.ResumenDeCierreDeGrupo;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * D10 (Pablo, 2026-12-08): lo AGREGADO de la reputacion. El conteo de personas por etapa y el resumen de cierre de un
 * grupo; ninguna de las dos respuestas lleva identificadores de persona. Parte de
 * {@link bo.aportaya.transparencia.web.generado.ReputacionApi}, en su propia clase como {@link RutasDePerfilEnGrupo}.
 */
abstract class RutasDeAgregados extends RutasDePerfilEnGrupo {

    private final SesionDeLaPeticion sesion;
    private ConsultarDistribucionPorEtapa distribucion;
    private ConsultarResumenDeCierreDeGrupo cierre;

    protected RutasDeAgregados(SesionDeLaPeticion sesion) {
        super(sesion);
        this.sesion = sesion;
    }

    @Autowired
    void conAgregados(ConsultarDistribucionPorEtapa distribucion, ConsultarResumenDeCierreDeGrupo cierre) {
        this.distribucion = distribucion;
        this.cierre = cierre;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<List<DistribucionDeEtapa>> consultarDistribucionPorEtapa() {
        Traza.marcarCasoDeUso("ETAPAS", "distribucion");
        return ResponseEntity.ok(distribucion.ejecutar(sesion.actual()).stream()
                .map(c -> new DistribucionDeEtapa(c.codigo(), c.nombre(), (int) c.orden(), (int) c.personas()))
                .toList());
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ResumenDeCierreDeGrupo> consultarResumenDeCierreDeGrupo(UUID grupoId) {
        Traza.marcarCasoDeUso("CIERRE", grupoId.toString());
        var r = cierre.ejecutar(grupoId, sesion.actual());
        return ResponseEntity.ok(new ResumenDeCierreDeGrupo(
                r.grupoId(),
                (int) r.totales().hechos(),
                (int) r.totales().suman(),
                (int) r.totales().restan(),
                (int) r.totales().personas(),
                r.porTipo().stream()
                        .map(t -> new ConteoPorTipoDeHecho(t.tipo(), (int) t.cantidad()))
                        .toList()));
    }
}
