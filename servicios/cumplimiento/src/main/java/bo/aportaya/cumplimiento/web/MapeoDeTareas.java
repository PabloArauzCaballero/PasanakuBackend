package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.AtenderTareasDeReclamo.Pagina;
import bo.aportaya.cumplimiento.dominio.TareaAbierta;
import bo.aportaya.cumplimiento.dominio.TareaAbierta.Desde;
import bo.aportaya.cumplimiento.dominio.TareaAbierta.Limite;
import bo.aportaya.cumplimiento.web.generado.modelo.LimiteDeReclamo;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeTareasDeReclamo;
import bo.aportaya.cumplimiento.web.generado.modelo.TareaDeReclamo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** CU-52 · de las tareas al contrato. De quien la rechazo o la tiene solo viaja si es quien mira. */
final class MapeoDeTareas {

    private MapeoDeTareas() {}

    /** El cursor va entero o no va. */
    static Desde desde(Boolean urgente, OffsetDateTime vence, UUID id) {
        if (urgente == null && vence == null && id == null) {
            return null;
        }
        if (urgente == null || vence == null || id == null) {
            throw new ErrorDeNegocio(CodigoError.de(52, 7), "Filtro de bandeja invalido: cursor a medias.");
        }
        return new Desde(urgente, vence, id);
    }

    static PaginaDeTareasDeReclamo pagina(Pagina p, UUID quien) {
        var salida = new PaginaDeTareasDeReclamo();
        salida.setItems(p.items().stream().map(t -> tarea(t, quien)).toList());
        salida.setHayMas(p.hayMas());
        return salida;
    }

    static TareaDeReclamo tarea(TareaAbierta t, UUID quien) {
        var r = new TareaDeReclamo();
        r.setTareaId(t.id());
        r.setReclamoId(t.reclamoId());
        r.setCodigo(t.codigo());
        r.setOrigen(TareaDeReclamo.OrigenEnum.fromValue(t.origenClase()));
        r.setDevolucionId(t.devolucionId());
        r.setMotivo(TareaDeReclamo.MotivoEnum.fromValue(t.motivo()));
        r.setRetirada(t.retirada());
        r.setRechazadaEn(t.rechazadaEn());
        r.setVenceEn(t.venceEn());
        r.setEstado(TareaDeReclamo.EstadoEnum.fromValue(t.estado()));
        r.setUrgente(t.urgente());
        r.setLaRechazaste(quien.equals(t.rechazadaPor()));
        r.setLaTenes(quien.equals(t.tomadaPor()));
        r.setTomadaEn(t.tomadaEn());
        return r;
    }

    static List<LimiteDeReclamo> limites(List<Limite> limites) {
        return limites.stream()
                .map(l -> {
                    var r = new LimiteDeReclamo();
                    r.setReclamoId(l.reclamoId());
                    r.setLimiteVigente(l.limiteVigente());
                    r.setAbierto(l.abierto());
                    r.setPorVencer(l.porVencer());
                    return r;
                })
                .toList();
    }
}
