package bo.aportaya.grupos.web;

import bo.aportaya.grupos.dominio.PedidoDeSustitucion;
import bo.aportaya.grupos.dominio.SustitucionQueEspera;
import bo.aportaya.grupos.web.generado.modelo.PaginaDeSustitucionesPendientes;
import bo.aportaya.grupos.web.generado.modelo.SolicitudSustitucion;
import bo.aportaya.grupos.web.generado.modelo.SustitucionPendiente;
import java.util.List;
import java.util.UUID;

/** Los pedidos de cambiar al administrador, con el motivo por el que esta sesion no puede decidir cada uno. */
final class MapeoDeSustituciones {

    private MapeoDeSustituciones() {}

    static SolicitudSustitucion pedido(PedidoDeSustitucion p) {
        var salida = new SolicitudSustitucion();
        salida.setId(p.id());
        salida.setGrupoId(p.grupoId());
        salida.setSalienteParticipanteId(p.salienteParticipanteId());
        salida.setEntranteParticipanteId(p.entranteParticipanteId());
        salida.setMotivo(p.motivo());
        salida.setSolicitadaPor(p.solicitadaPor());
        salida.setSolicitadaEn(p.solicitadaEn());
        return salida;
    }

    /** @param filas una mas que {@code limite} si hay otra pagina */
    static PaginaDeSustitucionesPendientes pagina(List<SustitucionQueEspera> filas, int limite, UUID quien) {
        var pagina = new PaginaDeSustitucionesPendientes();
        filas.stream().limit(limite).forEach(p -> pagina.addItemsItem(pendiente(p, quien)));
        if (filas.size() > limite) {
            var ultima = filas.get(limite - 1).pedido();
            pagina.setProximoDespuesDe(ultima.solicitadaEn());
            pagina.setProximoDespuesDeId(ultima.id());
        }
        return pagina;
    }

    private static SustitucionPendiente pendiente(SustitucionQueEspera p, UUID quien) {
        var salida = new SustitucionPendiente();
        salida.setPedidoId(p.pedido().id());
        salida.setGrupoId(p.pedido().grupoId());
        salida.setGrupoNombre(p.grupoNombre());
        salida.setSalienteUsuarioId(p.salienteUsuarioId());
        salida.setEntranteUsuarioId(p.entranteUsuarioId());
        salida.setSolicitadaPor(p.pedido().solicitadaPor());
        salida.setSolicitadaEn(p.pedido().solicitadaEn());
        salida.setMotivo(p.pedido().motivo());
        salida.setVenceEn(p.pedido().venceEn());
        if (p.pedido().solicitadaPor().equals(quien)) {
            salida.setImpedimento(SustitucionPendiente.ImpedimentoEnum.LA_PEDISTE);
        } else if (p.entranteUsuarioId().equals(quien)) {
            salida.setImpedimento(SustitucionPendiente.ImpedimentoEnum.TENES_PARTE);
        }
        return salida;
    }
}
