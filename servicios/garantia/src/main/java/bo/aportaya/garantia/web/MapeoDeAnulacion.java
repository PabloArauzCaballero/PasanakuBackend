package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes.Estado;
import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes.Pagina;
import bo.aportaya.garantia.web.generado.modelo.EstadoDeAnulacion;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeAnulacionesPendientes;
import bo.aportaya.garantia.web.generado.modelo.PropuestaDeAnulacion;
import bo.aportaya.garantia.web.generado.modelo.ResumenDeAnulacionPendiente;

/** Del caso de uso al contrato. Ni quien propuso ni la persona del expediente salen: solo {@code esMia}. */
final class MapeoDeAnulacion {

    private MapeoDeAnulacion() {}

    static EstadoDeAnulacion estado(Estado e) {
        var p = e.propuesta();
        return new EstadoDeAnulacion(
                e.expedienteId(),
                e.anulado(),
                e.impedimento() == null
                        ? null
                        : EstadoDeAnulacion.ImpedimentoEnum.fromValue(
                                e.impedimento().name()),
                p == null ? null : new PropuestaDeAnulacion(p.propuestaId(), p.motivo(), p.propuestaEn(), p.esMia()));
    }

    static PaginaDeAnulacionesPendientes pendientes(Pagina resultado, int pagina, int limite) {
        var items = resultado.items().stream()
                .map(i -> new ResumenDeAnulacionPendiente(
                        i.expedienteId(),
                        i.codigoExpediente(),
                        i.tipo(),
                        i.severidad(),
                        MapeoDeGarantia.dinero(i.montoInvolucrado()),
                        i.motivo(),
                        i.propuestaEn(),
                        i.esMia()))
                .toList();
        return new PaginaDeAnulacionesPendientes(items, pagina, limite, resultado.total());
    }
}
