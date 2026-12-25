package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ConsultarGruposTrabados;
import bo.aportaya.garantia.dominio.CuadreDeDisolucion;
import bo.aportaya.garantia.web.generado.modelo.AtrasoDelGrupoTrabado;
import bo.aportaya.garantia.web.generado.modelo.GrupoTrabado;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeGruposTrabados;
import bo.aportaya.garantia.web.generado.modelo.ReemplazoEnCurso;
import bo.aportaya.garantia.web.generado.modelo.VistaPreviaDeDisolucion;

/** «Grupos en problemas» hacia el contrato: identificadores, estados e importes; nunca quien es la persona. */
final class MapeoDeGruposTrabados {

    private MapeoDeGruposTrabados() {}

    static PaginaDeGruposTrabados pagina(ConsultarGruposTrabados.Pagina p, int pagina, int limite) {
        return new PaginaDeGruposTrabados(
                p.items().stream().map(MapeoDeGruposTrabados::grupo).toList(),
                pagina,
                limite,
                p.total(),
                p.accionesHabilitadas());
    }

    private static GrupoTrabado grupo(ConsultarGruposTrabados.Grupo g) {
        return new GrupoTrabado(
                g.grupoId(),
                g.desde(),
                g.atrasos().stream().map(MapeoDeGruposTrabados::atraso).toList());
    }

    private static AtrasoDelGrupoTrabado atraso(ConsultarGruposTrabados.Atraso a) {
        var salida = new AtrasoDelGrupoTrabado(
                a.expedienteId(),
                a.codigo(),
                a.estado(),
                AtrasoDelGrupoTrabado.SituacionEnum.fromValue(a.situacion().name()),
                a.diasDeAtraso(),
                MapeoDeGarantia.dinero(a.monto()),
                a.frenaLaEntrega());
        salida.setLimiteDeDescargo(a.limiteDeDescargo());
        a.reemplazo()
                .ifPresent(r -> salida.setReemplazo(
                        new ReemplazoEnCurso(r.reemplazoId(), ReemplazoEnCurso.EstadoEnum.fromValue(r.estado()))));
        return salida;
    }

    static VistaPreviaDeDisolucion vistaPrevia(CuadreDeDisolucion.Resultado r) {
        return new VistaPreviaDeDisolucion(
                MapeoDeGarantia.dinero(r.masaARepartir()),
                MapeoDeGarantia.dinero(r.totalADevolver()),
                MapeoDeGarantia.dinero(r.totalACobrar()),
                MapeoDeGarantia.dinero(r.diferencia()),
                r.liquidaciones().stream().map(MapeoDeGarantia::liquidacion).toList(),
                r.alcanza(),
                r.alcanzaConLoQueHay());
    }
}
