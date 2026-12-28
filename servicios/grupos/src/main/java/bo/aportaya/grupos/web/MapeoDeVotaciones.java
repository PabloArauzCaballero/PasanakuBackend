package bo.aportaya.grupos.web;

import bo.aportaya.grupos.dominio.VotacionParaFrenar;
import bo.aportaya.grupos.dominio.VotacionParaFrenar.Freno;
import bo.aportaya.grupos.web.generado.modelo.FrenoDeVotacion;
import bo.aportaya.grupos.web.generado.modelo.VotacionDeBackoffice;

/** Las votaciones que ve el backoffice, llevadas al contrato. */
final class MapeoDeVotaciones {

    private MapeoDeVotaciones() {}

    static VotacionDeBackoffice votacion(VotacionParaFrenar v) {
        var salida = new VotacionDeBackoffice(
                v.acuerdoId(),
                v.grupoId(),
                v.grupoCodigo(),
                v.grupoNombre(),
                VotacionDeBackoffice.TipoEnum.fromValue(v.tipo().aContrato()),
                VotacionDeBackoffice.EstadoEnum.fromValue(v.estado()),
                v.descripcion(),
                v.propuestoPor(),
                v.votos(),
                v.abiertaEn(),
                v.cierraEn());
        v.freno().map(MapeoDeVotaciones::freno).ifPresent(salida::setFreno);
        return salida;
    }

    static FrenoDeVotacion freno(Freno f) {
        return new FrenoDeVotacion(f.motivo(), f.frenadoPor(), f.frenadoEn());
    }
}
