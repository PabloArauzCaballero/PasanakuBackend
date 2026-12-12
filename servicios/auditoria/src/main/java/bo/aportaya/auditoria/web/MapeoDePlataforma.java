package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.ConsultarOperacionDePlataforma;
import bo.aportaya.auditoria.infraestructura.OperacionDePlataformaRepositorio;
import bo.aportaya.auditoria.web.generado.modelo.DespliegueRegistrado;
import bo.aportaya.auditoria.web.generado.modelo.EstadoDeIncidenteOperativo;
import bo.aportaya.auditoria.web.generado.modelo.HistorialDeDespliegues;
import bo.aportaya.auditoria.web.generado.modelo.IncidenteOperativo;
import bo.aportaya.auditoria.web.generado.modelo.ListaDeRespaldos;
import bo.aportaya.auditoria.web.generado.modelo.RespaldoRegistrado;
import bo.aportaya.auditoria.web.generado.modelo.ResultadoDeDespliegue;
import bo.aportaya.auditoria.web.generado.modelo.SalidaRegistroDeOperacion;
import bo.aportaya.auditoria.web.generado.modelo.SeveridadDeIncidenteOperativo;
import java.util.List;

/** Domain to contract for {@code /plataforma}. No logic: names and optional fields only. */
final class MapeoDePlataforma {

    private MapeoDePlataforma() {}

    static SalidaRegistroDeOperacion aContrato(OperacionDePlataformaRepositorio.Registro r) {
        return new SalidaRegistroDeOperacion(r.id(), r.duplicado());
    }

    static HistorialDeDespliegues aContrato(ConsultarOperacionDePlataforma.Historial h) {
        List<DespliegueRegistrado> items = h.items().stream()
                .map(f -> {
                    var d = new DespliegueRegistrado(
                            f.id(),
                            f.servicio(),
                            f.entorno(),
                            f.terminadoEn(),
                            ResultadoDeDespliegue.fromValue(f.resultado()),
                            f.desplegadoPor(),
                            DespliegueRegistrado.OrigenEnum.fromValue(f.origen()));
                    f.sha().ifPresent(d::setSha);
                    f.iniciadoEn().ifPresent(d::setIniciadoEn);
                    return d;
                })
                .toList();
        return new HistorialDeDespliegues(h.desde(), h.hasta(), items);
    }

    static ListaDeRespaldos aContrato(List<OperacionDePlataformaRepositorio.FilaDeRespaldo> filas) {
        return new ListaDeRespaldos(filas.stream()
                .map(f -> {
                    var r = new RespaldoRegistrado(
                            f.id(),
                            f.origen(),
                            f.archivo(),
                            f.tamanoBytes(),
                            f.sha256(),
                            RespaldoRegistrado.ResultadoEnum.fromValue(f.resultado()),
                            f.tomadoEn());
                    f.ultimaRestauracionProbadaEn().ifPresent(r::setUltimaRestauracionProbadaEn);
                    return r;
                })
                .toList());
    }

    static IncidenteOperativo aContrato(bo.aportaya.auditoria.dominio.IncidenteOperativo f) {
        var i = new IncidenteOperativo(
                f.id(),
                f.codigo(),
                f.titulo(),
                SeveridadDeIncidenteOperativo.fromValue(f.severidad()),
                f.sistemaAfectado(),
                EstadoDeIncidenteOperativo.fromValue(f.estado()),
                f.detectadoEn(),
                f.impactoUsuarios());
        f.resueltoEn().ifPresent(i::setResueltoEn);
        return i;
    }
}
