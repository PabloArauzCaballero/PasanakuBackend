package bo.aportaya.grupos.web;

import bo.aportaya.grupos.dominio.DestinatariosDeAvisos;

/** Del dominio al contrato: exactamente los campos declarados. */
final class MapeoDeDestinatarios {

    private MapeoDeDestinatarios() {}

    static bo.aportaya.grupos.web.generado.modelo.DestinatariosDeAvisos de(DestinatariosDeAvisos d) {
        var salida = new bo.aportaya.grupos.web.generado.modelo.DestinatariosDeAvisos();
        salida.setGrupoId(d.grupoId());
        salida.setNombre(d.nombre());
        salida.setCuposTotales(d.cuposTotales());
        salida.setFechaSorteo(d.fechaSorteo());
        salida.setCancelado(d.cancelado());
        salida.setIntegrantes(d.integrantes().stream()
                .map(i -> {
                    var x = new bo.aportaya.grupos.web.generado.modelo.DestinatarioDeAviso();
                    x.setParticipanteId(i.participanteId());
                    x.setUsuarioId(i.usuarioId());
                    x.setTurno(i.turno());
                    x.setFechaTurno(i.fechaTurno());
                    return x;
                })
                .toList());
        return salida;
    }
}
