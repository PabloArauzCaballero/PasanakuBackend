package bo.aportaya.aportes.web;

import bo.aportaya.aportes.aplicacion.CU21CobrarAporte;
import bo.aportaya.aportes.aplicacion.ConsultarEstadoDelParticipante;
import bo.aportaya.aportes.aplicacion.ConsultarPrimeraCuota;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDelPeriodo;
import bo.aportaya.aportes.aplicacion.ConsultarRecaudoDiario;
import bo.aportaya.aportes.aplicacion.GenerarObligacionesDelPeriodo;
import bo.aportaya.aportes.web.generado.modelo.CalendarioDeObligaciones;
import bo.aportaya.aportes.web.generado.modelo.CuotasDelPeriodo;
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
public class AportesController extends RutasDeObligacionesDelParticipante {

    private final ConsultarEstadoDelParticipante estados;
    private final ConsultarRecaudoDelPeriodo recaudos;
    private final GenerarObligacionesDelPeriodo calendario;
    private final SesionDeLaPeticion sesion;
    private final ConsultarRecaudoDiario recaudosDiarios;
    private final ConsultarPrimeraCuota primeraCuota;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<bo.aportaya.aportes.aplicacion.ConsultarCuotasDelPeriodo>
            cuotasDelPeriodo;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<
                    bo.aportaya.aportes.aplicacion.ConsultarExcepcionesDelGrupo>
            excepcionesDelGrupo;

    @org.springframework.beans.factory.annotation.Autowired
    private org.springframework.beans.factory.ObjectProvider<bo.aportaya.aportes.aplicacion.ConsultarAportadoDelGrupo>
            aportadoDelGrupo;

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
        super(cu21, sesion, grupos, conSaldo, obligacionesDelParticipante);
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

    /** B-15 / R8-18: cuantas cuotas tiene un periodo; lo pregunta la reconciliacion de {@code grupos} con su identidad. */
    @Override
    @Permiso("SERVICIO_GRUPOS")
    public ResponseEntity<CuotasDelPeriodo> consultarCuotasDelPeriodo(UUID periodoId) {
        Traza.marcarCasoDeUso("CU-21", periodoId.toString());
        int generadas = cuotasDelPeriodo.getObject().generadas(periodoId, sesion.actual());
        return ResponseEntity.ok(new CuotasDelPeriodo().periodoId(periodoId).generadas(generadas));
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

    /** F4.L5.M52 (CU-72): transparencia pregunta si el grupo tiene excepciones de conciliacion abiertas antes de sellar. */
    @Override
    @Permiso("SERVICIO_TRANSPARENCIA")
    public ResponseEntity<bo.aportaya.aportes.web.generado.modelo.ExcepcionesDelGrupo> consultarExcepcionesDelGrupo(
            UUID grupoId, java.time.OffsetDateTime desde, java.time.OffsetDateTime hasta) {
        Traza.marcarCasoDeUso("CU-72", grupoId.toString());
        int abiertas = excepcionesDelGrupo.getObject().abiertas(grupoId, desde, hasta, sesion.actual());
        var respuesta = new bo.aportaya.aportes.web.generado.modelo.ExcepcionesDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setDesde(desde);
        respuesta.setHasta(hasta);
        respuesta.setAbiertas(abiertas);
        return ResponseEntity.ok(respuesta);
    }

    /** CU-67 (dec8): garantia pide lo aportado por cada participante para disolver con las cifras de su dueno. */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<bo.aportaya.aportes.web.generado.modelo.AportadoDelGrupo> consultarAportadoPorParticipante(
            UUID grupoId) {
        Traza.marcarCasoDeUso("CU-67", grupoId.toString());
        var salida = aportadoDelGrupo.getObject().de(grupoId, sesion.actual());
        var respuesta = new bo.aportaya.aportes.web.generado.modelo.AportadoDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setPorMoneda(salida.stream()
                .map(m -> {
                    var b = new bo.aportaya.aportes.web.generado.modelo.AportadoEnUnaMoneda();
                    b.setMoneda(bo.aportaya.aportes.web.generado.modelo.AportadoEnUnaMoneda.MonedaEnum.fromValue(
                            m.moneda()));
                    b.setTotal(m.total().toPlainString());
                    b.setPorParticipante(m.porParticipante().stream()
                            .map(p -> {
                                var x = new bo.aportaya.aportes.web.generado.modelo.AportadoDeUnParticipante();
                                x.setParticipanteId(p.participanteId());
                                x.setAportado(p.aportado().toPlainString());
                                return x;
                            })
                            .toList());
                    return b;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    /**
     * El recaudo del pozo lo preguntan {@code entregas} y {@code garantia} con su identidad de servicio (F1.L1.M07,
     * regla 98.6). Paso 3 (contraer) hecho: {@code ENTREGA_EJECUTAR} ya no abre este recaudo, solo las dos
     * identidades de servicio.
     */
    @Override
    @Permiso("SERVICIO_ENTREGAS")
    @PermisoAlternativo("SERVICIO_GARANTIA")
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
