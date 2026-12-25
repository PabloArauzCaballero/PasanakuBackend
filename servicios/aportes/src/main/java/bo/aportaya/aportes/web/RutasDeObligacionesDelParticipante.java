package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.dominio.ObligacionAPagar;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.ResponseEntity;

/**
 * B-39 · las rutas con las que una persona ve SUS obligaciones (una, y las abiertas de una participacion propia). Separadas
 * de {@link AportesController} por responsabilidad y tamano (regla del barrido: 300 lineas), con el mismo patron que
 * {@link RutasDelCobroDeAportes}: mismas rutas, mismos permisos, mismo comportamiento. La consulta va por proveedor para que
 * las pruebas web que no tocan estas rutas no tengan que mockearla.
 */
abstract class RutasDeObligacionesDelParticipante extends RutasDelCobroDeAportes {

    private final SesionDeLaPeticion sesion;
    private final ObjectProvider<ConsultarObligacionesDelParticipante> obligacionesDelParticipante;

    protected RutasDeObligacionesDelParticipante(
            CU21CobrarAporte cu21,
            SesionDeLaPeticion sesion,
            HechosDeGrupos grupos,
            CU21PagarConSaldo conSaldo,
            ObjectProvider<ConsultarObligacionesDelParticipante> obligacionesDelParticipante) {
        super(cu21, sesion, grupos, conSaldo);
        this.sesion = sesion;
        this.obligacionesDelParticipante = obligacionesDelParticipante;
    }

    /**
     * B-39 · una obligacion propia con lo que falta pagar exacto. La de otra persona, o una inexistente, es 404 sin
     * cuerpo (F1.L1.M07): no se confirma que exista.
     */
    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante> consultarMiObligacion(
            UUID obligacionId) {
        Traza.marcarCasoDeUso("CU-21", obligacionId.toString());
        return obligacionesDelParticipante
                .getObject()
                .una(obligacionId, sesion.actual())
                .map(o -> ResponseEntity.ok(aObligacion(o, enProceso(List.of(o)))))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** B-39 · las abiertas de una participacion propia, paginadas por (vencimiento, id). Ajena: 404. */
    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<bo.aportaya.aportes.web.generado.modelo.PaginaDeObligaciones> listarMisObligacionesAbiertas(
            UUID participanteId, Integer limite, java.time.LocalDate despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());
        // El cursor va de a dos o no va: con uno solo la pagina siguiente seria ambigua.
        if ((despuesDe == null) != (despuesDeId == null)) {
            return ResponseEntity.badRequest().build();
        }
        return obligacionesDelParticipante
                .getObject()
                .abiertas(
                        participanteId,
                        limite == null ? 20 : limite,
                        java.util.Optional.ofNullable(despuesDe),
                        java.util.Optional.ofNullable(despuesDeId),
                        sesion.actual())
                .map(p -> {
                    var pagina = new bo.aportaya.aportes.web.generado.modelo.PaginaDeObligaciones();
                    var esperando = enProceso(p.items());
                    pagina.setItems(p.items().stream()
                            .map(o -> aObligacion(o, esperando))
                            .toList());
                    p.proximoDespuesDe().ifPresent(pagina::setProximoDespuesDe);
                    p.proximoDespuesDeId().ifPresent(pagina::setProximoDespuesDeId);
                    return ResponseEntity.ok(pagina);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private Set<UUID> enProceso(List<ObligacionAPagar> propias) {
        return obligacionesDelParticipante
                .getObject()
                .conPagoEnProceso(propias.stream().map(ObligacionAPagar::id).toList(), sesion.actual());
    }

    private static bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante aObligacion(
            ObligacionAPagar o, Set<UUID> esperando) {
        var salida = new bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante();
        salida.setObligacionId(o.id());
        salida.setGrupoId(o.grupoId());
        salida.setPeriodoId(o.periodoId());
        salida.setTipo(bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante.TipoEnum.fromValue(o.tipo()));
        salida.setPendiente(MapeoDeAportes.dinero(o.pendiente()));
        salida.setEstado(
                bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante.EstadoEnum.fromValue(o.estado()));
        salida.setVence(o.vence());
        salida.setPagoEnProceso(esperando.contains(o.id()));
        return salida;
    }
}
