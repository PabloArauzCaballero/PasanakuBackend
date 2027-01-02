package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.CU21PagarConSaldo;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarObligacionesPorVencer;
import bo.aportaya.aportes.aplicacion.HechosDeGrupos;
import bo.aportaya.aportes.dominio.ObligacionAPagar;
import bo.aportaya.aportes.dominio.ObligacionPorVencer.Cursor;
import bo.aportaya.aportes.web.generado.modelo.PaginaDeObligacionesPorVencer;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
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

    private ObjectProvider<ConsultarObligacionesPorVencer> porVencer;

    /** Por setter y por proveedor, como las demas piezas de la cadena. */
    @Autowired
    void conObligacionesPorVencer(ObjectProvider<ConsultarObligacionesPorVencer> porVencer) {
        this.porVencer = porVencer;
    }

    /** D-16: que cuotas recordar; solo la identidad de servicio de notificaciones (regla 98.6). */
    @Override
    @Permiso("SERVICIO_NOTIFICACIONES")
    public ResponseEntity<PaginaDeObligacionesPorVencer> listarObligacionesPorVencer(
            LocalDate desde, LocalDate hasta, Integer limite, LocalDate despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-81", desde.toString());
        if (desde.isAfter(hasta) || (despuesDe == null) != (despuesDeId == null)) {
            return ResponseEntity.badRequest().build();
        }
        var pagina = porVencer
                .getObject()
                .entre(
                        desde,
                        hasta,
                        Optional.ofNullable(despuesDe).map(f -> new Cursor(f, despuesDeId)),
                        limite == null ? 60 : limite,
                        sesion.actual());
        return ResponseEntity.ok(MapeoDeObligacionesPorVencer.de(pagina));
    }

    /**
     * B-39 · una obligacion propia con lo que falta pagar exacto. La de otra persona, o una inexistente, es 404 sin
     * cuerpo (F1.L1.M07): no se confirma que exista.
     */
    @Override
    @Permiso("BILLETERA_VER")
    @PermitidoEnRestriccion
    public ResponseEntity<bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante> consultarMiObligacion(
            UUID obligacionId) {
        Traza.marcarCasoDeUso("CU-21", obligacionId.toString());
        return obligacionesDelParticipante
                .getObject()
                .una(obligacionId, sesion.actual())
                .map(o -> ResponseEntity.ok(conElQr(aObligacion(o))))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** B-39 · las abiertas de una participacion propia, paginadas por (vencimiento, id). Ajena: 404. */
    @Override
    @Permiso("BILLETERA_VER")
    @PermitidoEnRestriccion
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
                    pagina.setItems(
                            p.items().stream().map(o -> conElQr(aObligacion(o))).toList());
                    p.proximoDespuesDe().ifPresent(pagina::setProximoDespuesDe);
                    p.proximoDespuesDeId().ifPresent(pagina::setProximoDespuesDeId);
                    return ResponseEntity.ok(pagina);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante conElQr(
            bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante salida) {
        salida.setCuotaPorQrDisponible(ofreceCuotaPorQr());
        return salida;
    }

    private static bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante aObligacion(ObligacionAPagar o) {
        var salida = new bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante();
        salida.setObligacionId(o.id());
        salida.setGrupoId(o.grupoId());
        salida.setPeriodoId(o.periodoId());
        salida.setTipo(bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante.TipoEnum.fromValue(o.tipo()));
        salida.setPendiente(MapeoDeAportes.dinero(o.pendiente()));
        salida.setEstado(
                bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante.EstadoEnum.fromValue(o.estado()));
        salida.setVence(o.vence());
        salida.setPagoEnProceso(o.pagoEnProceso());
        o.devolucionEnCamino().ifPresent(d -> salida.setDevolucionEnCamino(MapeoDeAportes.dinero(d)));
        return salida;
    }
}
