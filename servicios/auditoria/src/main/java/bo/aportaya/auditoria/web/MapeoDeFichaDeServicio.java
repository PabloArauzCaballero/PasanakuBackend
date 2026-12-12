package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.ConsultarFichaDeServicio;
import bo.aportaya.auditoria.web.generado.modelo.ContratoDeServicio;
import bo.aportaya.auditoria.web.generado.modelo.EstadoDeIncidenteOperativo;
import bo.aportaya.auditoria.web.generado.modelo.FichaDeServicio;
import bo.aportaya.auditoria.web.generado.modelo.IncidenteOperativo;
import bo.aportaya.auditoria.web.generado.modelo.SaludDeServicio;
import bo.aportaya.auditoria.web.generado.modelo.SeveridadDeIncidenteOperativo;
import java.math.BigDecimal;
import java.time.ZoneOffset;

/**
 * The service card to the contract. Numbers travel as strings with their scale (same rule as the rest of
 * {@link IndicadoresController}); a field no source provides stays absent instead of becoming an empty string.
 */
final class MapeoDeFichaDeServicio {

    private MapeoDeFichaDeServicio() {}

    static FichaDeServicio aContrato(ConsultarFichaDeServicio.Ficha ficha) {
        var s = ficha.servicio();
        var cuerpo = new FichaDeServicio(
                s.id(),
                s.lenguaje(),
                s.stack(),
                s.prefijos(),
                ficha.incidentes().stream()
                        .map(MapeoDeFichaDeServicio::incidente)
                        .toList());
        cuerpo.setNombre(s.nombre());
        cuerpo.setProposito(s.proposito());
        cuerpo.setModulo(s.modulo());
        cuerpo.setEsquema(s.esquema());
        cuerpo.setRolDeBase(s.rolDeBase());
        if (s.fuentes() != null) {
            cuerpo.setFuentes(s.fuentes());
        }
        if (s.contrato() != null) {
            var c = new ContratoDeServicio(s.contrato().ruta(), s.contrato().rutas());
            c.setTitulo(s.contrato().titulo());
            c.setVersion(s.contrato().version());
            c.setDescripcion(s.contrato().descripcion());
            cuerpo.setContrato(c);
        }
        ficha.salud().ifPresent(r -> {
            var salud = new SaludDeServicio(
                    r.servicio(),
                    SaludDeServicio.EstadoEnum.fromValue(r.estado().name()));
            r.latenciaMs().ifPresent(salud::setLatenciaMs);
            ficha.disponibilidad().ifPresent(d -> {
                salud.setMinutosMedidos30d(d.minutosMedidos());
                d.disponibilidad().map(BigDecimal::toPlainString).ifPresent(salud::setDisponibilidad30d);
                d.ultimaInterrupcion().map(i -> i.atOffset(ZoneOffset.UTC)).ifPresent(salud::setUltimaInterrupcion);
            });
            ficha.presupuestoRestante().map(BigDecimal::toPlainString).ifPresent(salud::setPresupuestoErrorRestante);
            cuerpo.setSalud(salud);
        });
        cuerpo.setObjetivoSlo(ficha.objetivoSlo().toPlainString());
        ficha.sloIncumplido().ifPresent(cuerpo::setSloIncumplido);
        return cuerpo;
    }

    private static IncidenteOperativo incidente(bo.aportaya.auditoria.dominio.IncidenteOperativo f) {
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
