package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.dominio.GrupoDeErrores;
import bo.aportaya.auditoria.web.generado.modelo.ErrorDeClienteAgrupado;
import bo.aportaya.auditoria.web.generado.modelo.ErrorDeClienteEnVersion;
import bo.aportaya.auditoria.web.generado.modelo.EstadoDeErrorDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.FichaDeErrorDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeErroresDeCliente;
import bo.aportaya.auditoria.web.generado.modelo.SuperficieDeCliente;

/** CU-190 · Del dominio al contrato: nombres y opcionales, nada mas. */
final class MapeoDeErroresDeCliente {

    private MapeoDeErroresDeCliente() {}

    static PaginaDeErroresDeCliente aContrato(GrupoDeErrores.Pagina p, int descartados) {
        return new PaginaDeErroresDeCliente(
                p.items().stream().map(MapeoDeErroresDeCliente::aContrato).toList(), p.total(), descartados);
    }

    static FichaDeErrorDeCliente aContrato(GrupoDeErrores.Ficha f) {
        return new FichaDeErrorDeCliente(
                aContrato(f.grupo()),
                f.pasos(),
                f.versiones().stream()
                        .map(v -> new ErrorDeClienteEnVersion(v.version(), v.veces(), v.sesiones(), v.ultimaVezEn()))
                        .toList(),
                f.trazas());
    }

    private static ErrorDeClienteAgrupado aContrato(GrupoDeErrores g) {
        var e = new ErrorDeClienteAgrupado(
                g.id(),
                SuperficieDeCliente.fromValue(g.superficie()),
                g.tipo(),
                g.pantalla(),
                EstadoDeErrorDeCliente.fromValue(g.estado()),
                g.veces(),
                g.sesiones(),
                g.ultimaVersion(),
                g.primeraVezEn(),
                g.ultimaVezEn());
        g.codigo().ifPresent(e::setCodigo);
        g.resueltoEn().ifPresent(e::setResueltoEn);
        return e;
    }
}
