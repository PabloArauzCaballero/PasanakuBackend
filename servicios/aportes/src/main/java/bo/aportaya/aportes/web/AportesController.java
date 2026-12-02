package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.web.generado.modelo.CalendarioDeObligaciones;
import bo.aportaya.aportes.web.generado.modelo.DiaSalteadoDelCalendario;
import bo.aportaya.aportes.web.generado.modelo.EstadoDelParticipante;
import bo.aportaya.aportes.web.generado.modelo.LineaDelCalendario;
import bo.aportaya.aportes.web.generado.modelo.Morosos;
import bo.aportaya.aportes.web.generado.modelo.ObligacionPendiente;
import bo.aportaya.aportes.web.generado.modelo.PrimeraCuota;
import bo.aportaya.aportes.web.generado.modelo.RecaudoDelPeriodo;
import bo.aportaya.aportes.web.generado.modelo.RecaudoDiario;
import bo.aportaya.aportes.web.generado.modelo.RecaudoDiarioPorMoneda;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * La pagina de {@code /aportes}: traduce y delega, sin logica.
 *
 * <p>La clave de idempotencia entra por cabecera y **se le pasa al caso de uso**, que
 * es quien la valida antes de escribir (invariante 7). Aca no se decide nada sobre
 * ella: comprobarla en la pagina dejaria la ventana entre la comprobacion y el
 * {@code INSERT} abierta para el segundo intento.
 */
@RestController
public class AportesController extends RutasDelCobroDeAportes {

    private final ConsultarEstadoDelParticipante estados;
    private final ConsultarRecaudoDelPeriodo recaudos;
    private final GenerarObligacionesDelPeriodo calendario;
    private final SesionDeLaPeticion sesion;
    private final ConsultarRecaudoDiario recaudosDiarios;
    private final ConsultarPrimeraCuota primeraCuota;
    private final org.springframework.beans.factory.ObjectProvider<
                    bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante>
            obligacionesDelParticipante;

    public AportesController(
            CU21CobrarAporte cu21,
            ConsultarEstadoDelParticipante estados,
            ConsultarRecaudoDelPeriodo recaudos,
            GenerarObligacionesDelPeriodo calendario,
            SesionDeLaPeticion sesion,
            bo.aportaya.aportes.aplicacion.HechosDeGrupos grupos,
            ConsultarRecaudoDiario recaudosDiarios,
            ConsultarPrimeraCuota primeraCuota,
            bo.aportaya.aportes.aplicacion.CU21PagarConSaldo conSaldo,
            // B-39: por proveedor, para que las pruebas web que no tocan estas rutas no tengan que mockearlo.
            org.springframework.beans.factory.ObjectProvider<
                            bo.aportaya.aportes.aplicacion.ConsultarObligacionesDelParticipante>
                    obligacionesDelParticipante) {
        super(cu21, sesion, grupos, conSaldo);
        this.obligacionesDelParticipante = obligacionesDelParticipante;
        this.recaudosDiarios = recaudosDiarios;
        this.primeraCuota = primeraCuota;
        this.estados = estados;
        this.recaudos = recaudos;
        this.calendario = calendario;
        this.sesion = sesion;
    }

    /**
     * Lo que este servicio le contesta a los otros sobre un participante.
     *
     * <p>Existe para que {@code grupos} y {@code nucleo-financiero} decidan sin leer
     * este esquema (invariante 11), y para que el dato no lo afirme quien pide.
     */
    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<EstadoDelParticipante> consultarEstadoDelParticipante(UUID participanteId) {
        Traza.marcarCasoDeUso("CU-21", participanteId.toString());

        // F1.L1.M07 (BOLA): el estado de otro participante es 404, sin confirmar que existe.
        var encontrado = estados.delUsuario(participanteId, sesion.actual());
        if (encontrado.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        var estado = encontrado.get();

        var respuesta = new EstadoDelParticipante();
        respuesta.setAlDia(estado.alDia());
        respuesta.setTotalAportado(MapeoDeAportes.importe(estado.totalAportado()));
        respuesta.setDeudaVigente(MapeoDeAportes.importe(estado.deudaVigente()));
        respuesta.setPorAportar(MapeoDeAportes.importe(estado.porAportar()));
        respuesta.setObligacionesAbiertas(estado.obligacionesAbiertas());
        respuesta.setMoneda(EstadoDelParticipante.MonedaEnum.fromValue(estado.moneda()));
        return ResponseEntity.ok(respuesta);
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
                .map(o -> ResponseEntity.ok(aObligacion(o)))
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
                    pagina.setItems(p.items().stream()
                            .map(AportesController::aObligacion)
                            .toList());
                    p.proximoDespuesDe().ifPresent(pagina::setProximoDespuesDe);
                    p.proximoDespuesDeId().ifPresent(pagina::setProximoDespuesDeId);
                    return ResponseEntity.ok(pagina);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante aObligacion(
            bo.aportaya.aportes.dominio.ObligacionAPagar o) {
        var salida = new bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante();
        salida.setObligacionId(o.id());
        salida.setGrupoId(o.grupoId());
        salida.setPeriodoId(o.periodoId());
        salida.setTipo(bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante.TipoEnum.fromValue(o.tipo()));
        salida.setPendiente(MapeoDeAportes.dinero(o.pendiente()));
        salida.setEstado(
                bo.aportaya.aportes.web.generado.modelo.ObligacionDelParticipante.EstadoEnum.fromValue(o.estado()));
        salida.setVence(o.vence());
        return salida;
    }

    /**
     * F1.L1.M07 (BOLA, regla 98.6): cuantos morosos tiene un grupo lo pregunta {@code grupos} con su identidad de
     * servicio para decidir un ingreso, no una persona: con {@code BILLETERA_VER} cualquiera contaba los morosos de un
     * grupo ajeno. No hay pantalla que lo pida.
     */
    @Override
    @Permiso("SERVICIO_GRUPOS")
    public ResponseEntity<Morosos> contarMorosos(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-21", grupoId.toString());

        var respuesta = new Morosos();
        respuesta.setGrupoId(grupoId);
        respuesta.setMorosos(estados.morososDelGrupo(grupoId, sesion.actual()));
        return ResponseEntity.ok(respuesta);
    }

    /**
     * Que cupos pagaron la cuota 1. Lo pregunta CU-60 antes de comprometer el sorteo (R-GRP-20): sin leer este esquema
     * y sin que lo afirme quien quiere sortear. Solo identificadores de cupo: nada de personas ni importes.
     * F1.L1.M07: lo pregunta {@code grupos} con su identidad de servicio, no una persona.
     */
    @Override
    @Permiso("SERVICIO_GRUPOS")
    public ResponseEntity<PrimeraCuota> consultarPrimeraCuota(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-60", grupoId.toString());

        var estado = primeraCuota.delGrupo(grupoId, sesion.actual());
        var respuesta = new PrimeraCuota();
        respuesta.setGrupoId(grupoId);
        respuesta.setPeriodoId(estado.periodoId().orElse(null));
        respuesta.setCuposPagados(estado.cuposPagados());
        respuesta.setCuposPendientes(estado.cuposPendientes());
        return ResponseEntity.ok(respuesta);
    }

    /**
     * Cuanto del pozo del periodo es caja confirmada.
     *
     * <p>Lo pide {@code entregas} antes de liquidar. El permiso es el de quien ejecuta la
     * entrega: el token del usuario viaja en la llamada entre servicios.
     */
    /**
     * Lo recaudado de un dia, por moneda: lo pide {@code nucleo-financiero} para cerrar el dia (CU-51) con
     * el token de quien cierra. Contabilidad lo opera; Auditoria lo lee.
     */
    @Override
    @Permiso("CONTABILIDAD")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<RecaudoDiario> consultarRecaudoDiario(LocalDate fecha) {
        Traza.marcarCasoDeUso("CU-51", fecha.toString());
        var salida = recaudosDiarios.ejecutar(fecha, sesion.actual());
        var respuesta = new RecaudoDiario();
        respuesta.setFecha(salida.fecha());
        respuesta.setZonaHoraria(salida.zonaHoraria());
        respuesta.setExcepcionesAbiertas(salida.excepcionesAbiertas());
        respuesta.setPorMoneda(salida.porMoneda().stream()
                .map(m -> {
                    var r = new RecaudoDiarioPorMoneda();
                    r.setMoneda(m.moneda());
                    r.setTotalRecaudado(MapeoDeAportes.importe(m.recaudado()));
                    r.setTotalConciliado(MapeoDeAportes.importe(m.conciliado()));
                    r.setTotalExcepciones(MapeoDeAportes.importe(m.excepciones()));
                    r.setCantidadPagos(m.pagos());
                    return r;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    /**
     * El recaudo del pozo lo preguntan {@code entregas} y {@code garantia} con su identidad de servicio (F1.L1.M07,
     * regla 98.6). {@code ENTREGA_EJECUTAR} queda solo mientras se despliegan las credenciales de servicio: se retira en
     * el paso 3 (contraer), cuando los dos lleguen con la suya.
     */
    @Override
    @Permiso("SERVICIO_ENTREGAS")
    // SERVICIO_GRUPOS (EJEC8 R8-18): la reconciliacion de grupos pregunta si un periodo ABIERTO ya tiene cuotas
    // (200 = si; 422 AP-CU21-05 = no). Son datos del propio grupo de quien pregunta.
    @PermisoAlternativo({"SERVICIO_GARANTIA", "ENTREGA_EJECUTAR", "SERVICIO_GRUPOS"})
    public ResponseEntity<RecaudoDelPeriodo> consultarRecaudoDelPeriodo(UUID periodoId) {
        Traza.marcarCasoDeUso("CU-21", periodoId.toString());

        var salida = recaudos.ejecutar(periodoId, sesion.actual());

        var respuesta = new RecaudoDelPeriodo();
        respuesta.setPeriodoId(salida.periodoId());
        respuesta.setGrupoId(salida.grupoId());
        respuesta.setCorteEn(salida.corteEn());
        respuesta.setPozo(MapeoDeAportes.dinero(salida.recaudo().pozo()));
        respuesta.setConfirmado(MapeoDeAportes.dinero(salida.recaudo().confirmado()));
        respuesta.setCubiertoMutual(MapeoDeAportes.dinero(salida.recaudo().cubiertoMutual()));
        respuesta.setFaltante(MapeoDeAportes.dinero(salida.recaudo().faltante()));
        respuesta.setPendientes(salida.recaudo().pendientes().stream()
                .map(p -> {
                    var o = new ObligacionPendiente();
                    o.setObligacionId(p.obligacionId());
                    o.setMonto(MapeoDeAportes.dinero(p.monto()));
                    return o;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    /**
     * El calendario de obligaciones del periodo: una por cupo, sin duplicar. Lo dispara quien opera
     * la plataforma; todo lo que se escribe lo afirma `grupos`, no el cuerpo (que no existe).
     */
    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<CalendarioDeObligaciones> generarObligacionesDelPeriodo(UUID periodoId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-21", periodoId.toString());

        var salida = calendario.generar(periodoId, sesion.actual());

        var respuesta = new CalendarioDeObligaciones();
        respuesta.setPeriodoId(salida.periodoId());
        respuesta.setGrupoId(salida.grupoId());
        respuesta.setTurno(salida.turno());
        respuesta.setFechaContractual(salida.fechaContractual());
        respuesta.setFechaDeLiquidacion(salida.fechaDeLiquidacion());
        respuesta.setCorridaPorNoHabil(salida.corridaPorNoHabil());
        respuesta.setCreadas(salida.creadas());
        respuesta.setDiasSalteados(salida.diasSalteados().stream()
                .map(d -> {
                    var dia = new DiaSalteadoDelCalendario();
                    dia.setFecha(d.fecha());
                    dia.setMotivo(d.motivo());
                    return dia;
                })
                .toList());
        respuesta.setObligaciones(salida.calendario().stream()
                .map(l -> {
                    var linea = new LineaDelCalendario();
                    linea.setObligacionId(l.obligacionId());
                    linea.setCupoId(l.cupoId());
                    linea.setTitularParticipanteId(l.titularParticipanteId());
                    linea.setTurno(l.turno());
                    linea.setMonto(MapeoDeAportes.dinero(l.monto()));
                    linea.setEstado(l.estado());
                    linea.setFechaContractual(l.fechaContractual());
                    linea.setFechaDeLiquidacion(l.fechaDeLiquidacion());
                    linea.setFinDeGracia(l.finDeGracia());
                    linea.setEsNueva(l.esNueva());
                    return linea;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }
}
