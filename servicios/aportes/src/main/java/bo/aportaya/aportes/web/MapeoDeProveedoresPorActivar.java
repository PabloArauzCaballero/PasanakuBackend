package bo.aportaya.aportes.web;

import bo.aportaya.aportes.dominio.ProveedorQueEspera;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeProveedoresPorActivar;
import bo.aportaya.aportes.web.generado.modelo.ProveedorPorActivar;
import java.util.List;
import java.util.UUID;

/** La pagina de proveedores por activar, con el motivo por el que esta sesion no puede decidir cada uno. */
final class MapeoDeProveedoresPorActivar {

    private MapeoDeProveedoresPorActivar() {}

    /** @param filas una mas que {@code limite} si hay otra pagina */
    static PaginaDeProveedoresPorActivar pagina(List<ProveedorQueEspera> filas, int limite, UUID quien) {
        var pagina = new PaginaDeProveedoresPorActivar();
        filas.stream().limit(limite).forEach(p -> pagina.addItemsItem(uno(p, quien)));
        if (filas.size() > limite) {
            var ultima = filas.get(limite - 1);
            pagina.setProximoDespuesDe(ultima.solicitadoEn());
            pagina.setProximoDespuesDeId(ultima.id());
        }
        return pagina;
    }

    private static ProveedorPorActivar uno(ProveedorQueEspera p, UUID quien) {
        var salida = new ProveedorPorActivar();
        salida.setProveedorId(p.id());
        salida.setCodigo(p.codigo());
        salida.setNombre(p.nombre());
        salida.setTipo(ProveedorPorActivar.TipoEnum.fromValue(p.tipo()));
        salida.setUrlBase(p.urlBase());
        salida.setComisionFija(p.comisionFija());
        salida.setComisionPorcentual(p.comisionPorcentual());
        salida.setSoportaWebhook(p.soportaWebhook());
        salida.setSoportaConsultaEstado(p.soportaConsultaEstado());
        salida.setPrioridad(p.prioridad());
        salida.setSolicitadoPor(p.solicitadoPor());
        salida.setSolicitadoEn(p.solicitadoEn());
        salida.setMotivo(p.motivo());
        if (p.solicitadoPor().equals(quien)) {
            salida.setImpedimento(ProveedorPorActivar.ImpedimentoEnum.LA_PEDISTE);
        }
        return salida;
    }
}
