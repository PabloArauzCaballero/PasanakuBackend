package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes.MiCaso;
import bo.aportaya.garantia.web.generado.modelo.EvidenciaDeMiExpediente;
import bo.aportaya.garantia.web.generado.modelo.MiExpediente;
import bo.aportaya.garantia.web.generado.modelo.VistaDeMiApelacion;

/** Un expediente propio, a la forma del contrato. No lleva quien resolvio ni la URL o el hash de la evidencia. */
final class MapeoDeMisExpedientes {

    private MapeoDeMisExpedientes() {}

    static MiExpediente de(MiCaso c) {
        return new MiExpediente(
                c.expedienteId(),
                c.codigoExpediente(),
                c.tipo(),
                MapeoDeGarantia.dinero(c.montoInvolucrado()),
                c.abiertoEn(),
                c.obligacionId(),
                MiExpediente.SituacionEnum.fromValue(c.situacion().name()),
                c.descargoHasta(),
                c.apelarHasta(),
                c.evidencias().stream()
                        .map(x -> new EvidenciaDeMiExpediente(x.tipo(), x.descripcion(), x.fechaHora()))
                        .toList(),
                c.descargo().map(MapeoDeExpediente::descargo).orElse(null),
                c.apelacion()
                        .map(a -> new VistaDeMiApelacion(
                                VistaDeMiApelacion.EstadoEnum.fromValue(a.estado()),
                                a.argumento(),
                                a.presentadaEn(),
                                a.resolverAntesDe(),
                                a.resolucion(),
                                a.resueltaEn()))
                        .orElse(null));
    }
}
