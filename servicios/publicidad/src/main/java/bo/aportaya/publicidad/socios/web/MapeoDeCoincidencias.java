package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.aplicacion.CoincidenciasDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.CoincidenciaDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeCoincidencias;

/** Las coincidencias del dominio al contrato (E7, CU-143), con el documento enmascarado. */
public final class MapeoDeCoincidencias {

    private MapeoDeCoincidencias() {}

    public static PaginaDeCoincidencias pagina(CoincidenciasDeSocio.Pagina p) {
        var salida = new PaginaDeCoincidencias(
                p.items().stream().map(MapeoDeCoincidencias::coincidencia).toList());
        p.proximoCursor().ifPresent(salida::proximoCursor);
        return salida;
    }

    public static CoincidenciaDeSocio coincidencia(bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio c) {
        return new CoincidenciaDeSocio(
                        c.cribadoId(),
                        c.socioId(),
                        c.razonSocial(),
                        c.delNegocio()
                                ? CoincidenciaDeSocio.SobreEnum.NEGOCIO
                                : CoincidenciaDeSocio.SobreEnum.BENEFICIARIO,
                        c.nombre(),
                        c.documentoEnmascarado(),
                        estado(c),
                        c.intervine(),
                        c.listasSimuladas(),
                        c.desde())
                .laConfirme(c.laConfirme());
    }

    private static CoincidenciaDeSocio.EstadoEnum estado(bo.aportaya.publicidad.socios.dominio.CoincidenciaDeSocio c) {
        if (c.porAclarar()) {
            return CoincidenciaDeSocio.EstadoEnum.POR_ACLARAR;
        }
        if (c.confirmada()) {
            return CoincidenciaDeSocio.EstadoEnum.CONFIRMADA;
        }
        return c.esperaDatos()
                ? CoincidenciaDeSocio.EstadoEnum.ESPERA_DATOS
                : CoincidenciaDeSocio.EstadoEnum.POR_RESOLVER;
    }
}
