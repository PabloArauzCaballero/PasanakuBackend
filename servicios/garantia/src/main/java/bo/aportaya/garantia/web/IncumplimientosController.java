package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarAtrasosDelGrupo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.garantia.web.generado.IncumplimientosApi;
import bo.aportaya.garantia.web.generado.modelo.AtrasoDeUnaObligacion;
import bo.aportaya.garantia.web.generado.modelo.AtrasosDelGrupo;
import bo.aportaya.garantia.web.generado.modelo.EntradaApelacion;
import bo.aportaya.garantia.web.generado.modelo.EntradaDeclaracion;
import bo.aportaya.garantia.web.generado.modelo.EntradaDescargo;
import bo.aportaya.garantia.web.generado.modelo.EntradaReemplazo;
import bo.aportaya.garantia.web.generado.modelo.EntradaResolucionApelacion;
import bo.aportaya.garantia.web.generado.modelo.EntradaResolucionDescargo;
import bo.aportaya.garantia.web.generado.modelo.EntradaRestriccion;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeDescargosPendientes;
import bo.aportaya.garantia.web.generado.modelo.ResumenDeDescargoPendiente;
import bo.aportaya.garantia.web.generado.modelo.SalidaApelacion;
import bo.aportaya.garantia.web.generado.modelo.SalidaDeclaracion;
import bo.aportaya.garantia.web.generado.modelo.SalidaDescargo;
import bo.aportaya.garantia.web.generado.modelo.SalidaEjecucionAval;
import bo.aportaya.garantia.web.generado.modelo.SalidaReemplazo;
import bo.aportaya.garantia.web.generado.modelo.SalidaResolucionApelacion;
import bo.aportaya.garantia.web.generado.modelo.SalidaResolucionDescargo;
import bo.aportaya.garantia.web.generado.modelo.SalidaRestriccion;
import bo.aportaya.garantia.web.generado.modelo.VistaDeDescargo;
import bo.aportaya.garantia.web.generado.modelo.VistaDeEvidencia;
import bo.aportaya.garantia.web.generado.modelo.VistaDeExpediente;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /incumplimientos}: el debido proceso completo.
 *
 * <p>Declarar, descargar, resolver y recien despues cubrir o ejecutar el aval son pasos
 * separados **porque el orden es el debido proceso**: cubrir antes de vencer el plazo de
 * descargo seria sancionar a alguien que todavia no fue oido.
 */
@RestController
public class IncumplimientosController implements IncumplimientosApi {

    private final CU25DeclararIncumplimiento cu25;
    private final ConsultarExpediente lectura;
    private final ApelacionDelDescargo apelacion;
    private final CU27RestringirDeudor cu27;
    private final CU66ReemplazarParticipante cu66;
    private final ReclamosEnCurso reclamos;
    private final SesionDeLaPeticion sesion;
    private final ObjectProvider<ConsultarAtrasosDelGrupo> atrasosDelGrupo;

    public IncumplimientosController(
            CU25DeclararIncumplimiento cu25,
            ConsultarExpediente lectura,
            ApelacionDelDescargo apelacion,
            CU27RestringirDeudor cu27,
            CU66ReemplazarParticipante cu66,
            ReclamosEnCurso reclamos,
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarAtrasosDelGrupo> atrasosDelGrupo) {
        this.cu25 = cu25;
        this.lectura = lectura;
        this.apelacion = apelacion;
        this.cu27 = cu27;
        this.cu66 = cu66;
        this.reclamos = reclamos;
        this.sesion = sesion;
        this.atrasosDelGrupo = atrasosDelGrupo;
    }

    /** H3.S7.M3 · transparencia pregunta en que quedo cada atraso del grupo para «Grupo perfecto». */
    @Override
    @Permiso("SERVICIO_TRANSPARENCIA")
    public ResponseEntity<AtrasosDelGrupo> consultarAtrasosDelGrupo(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-74", grupoId.toString());
        var atrasos = atrasosDelGrupo.getObject().de(grupoId, sesion.actual());
        var respuesta = new AtrasosDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setAtrasos(atrasos.stream()
                .map(a -> {
                    var x = new AtrasoDeUnaObligacion();
                    x.setObligacionId(a.obligacionId());
                    x.setResolucion(AtrasoDeUnaObligacion.ResolucionEnum.fromValue(
                            a.resolucion().name()));
                    return x;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaDeclaracion> declararIncumplimiento(UUID idempotencyKey, EntradaDeclaracion cuerpo) {
        Traza.marcarCasoDeUso("CU-25", cuerpo.getCodigoExpediente());

        var salida = cu25.declarar(
                new CU25DeclararIncumplimiento.EntradaDeclaracion(
                        cuerpo.getCodigoExpediente(),
                        cuerpo.getUsuarioId(),
                        cuerpo.getParticipanteId(),
                        cuerpo.getGrupoId(),
                        cuerpo.getPeriodoId(),
                        cuerpo.getCupoId(),
                        cuerpo.getObligacionId(),
                        cuerpo.getTipo().getValue(),
                        cuerpo.getSeveridad().getValue(),
                        cuerpo.getOrigenDeteccion().getValue(),
                        MapeoDeGarantia.dinero(cuerpo.getMontoInvolucrado()),
                        cuerpo.getDiasMora(),
                        Boolean.TRUE.equals(cuerpo.getAfectoALaEntrega()),
                        cuerpo.getTipoDeEvidencia().getValue(),
                        cuerpo.getDescripcionDeLaEvidencia(),
                        cuerpo.getUrlDeLaEvidencia(),
                        cuerpo.getHashDeLaEvidencia()),
                sesion.actual());

        var respuesta = new SalidaDeclaracion();
        respuesta.setExpedienteId(salida.expedienteId());
        respuesta.setCodigoExpediente(salida.codigoExpediente());
        respuesta.setEstado(salida.estado());
        respuesta.setPuedeDescargarHasta(salida.puedeDescargarHasta());
        respuesta.setEsNuevo(salida.esNuevo());

        var estado = salida.esNuevo() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaDescargo> presentarDescargo(UUID expedienteId, EntradaDescargo cuerpo) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());

        var salida = cu25.presentarDescargo(
                new CU25DeclararIncumplimiento.EntradaDescargo(
                        expedienteId, cuerpo.getArgumento(), cuerpo.getEvidenciasJson()),
                sesion.actual());

        var respuesta = new SalidaDescargo();
        respuesta.setDescargoId(salida.descargoId());
        respuesta.setEstado(salida.estado());
        respuesta.setEsNuevo(salida.esNuevo());

        var estado = salida.esNuevo() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    /** P-12 · la cola de Cumplimiento: descargos presentados que nadie resolvio. Paginado, del mas antiguo al mas nuevo. */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<PaginaDeDescargosPendientes> listarDescargosPendientes(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-25", "descargos-pendientes");
        var resultado = lectura.pendientes(pagina, limite, sesion.actual(), OrigenDeLaPeticion.ip());
        var salida = new PaginaDeDescargosPendientes();
        salida.setPagina(pagina);
        salida.setLimite(limite);
        salida.setTotal(resultado.total());
        salida.setItems(resultado.items().stream()
                .map(d -> new ResumenDeDescargoPendiente(
                        d.expedienteId(),
                        d.codigoExpediente(),
                        d.tipo(),
                        d.severidad(),
                        ResumenDeDescargoPendiente.EstadoDelDescargoEnum.fromValue(d.estadoDelDescargo()),
                        MapeoDeGarantia.dinero(d.montoInvolucrado()),
                        d.presentadoEn()))
                .toList());
        return ResponseEntity.ok(salida);
    }

    /** P-12 · el expediente con su descargo y su evidencia por referencia: lo que se lee antes de resolver (91.4). */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<VistaDeExpediente> consultarExpediente(UUID expedienteId) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        var v = lectura.expediente(expedienteId, sesion.actual(), OrigenDeLaPeticion.ip());
        var salida = new VistaDeExpediente(
                v.expedienteId(),
                v.codigoExpediente(),
                v.tipo(),
                v.severidad(),
                v.estado(),
                MapeoDeGarantia.dinero(v.montoInvolucrado()),
                v.diasMoraAlDetectar(),
                v.numeroReincidencia(),
                v.notificadoEn(),
                v.fechaLimiteSubsanacion(),
                v.descargo()
                        .map(d -> new VistaDeDescargo(
                                d.id(),
                                VistaDeDescargo.EstadoEnum.fromValue(d.estado()),
                                d.argumento(),
                                d.evidenciasJson(),
                                d.presentadoEn(),
                                d.resolucion(),
                                d.resueltoEn()))
                        .orElse(null),
                v.evidencias().stream()
                        .map(x -> new VistaDeEvidencia(
                                x.id(),
                                VistaDeEvidencia.TipoEnum.fromValue(x.tipo()),
                                x.descripcion(),
                                x.urlArchivo(),
                                x.hashArchivo(),
                                x.fechaHora()))
                        .toList());
        return ResponseEntity.ok(salida);
    }

    /**
     * P-12 (decision de Pablo, 2026-12-02): el descargo lo resuelve CUMPLIMIENTO desde el backoffice, no el organizador.
     * Con {@code GRUPO_ADMINISTRAR} nadie podia usarlo: el organizador lo tenia, pero la RLS de
     * {@code registro_incumplimiento} no le deja ver el expediente ajeno («no existe»), y el operador que si lo ve no
     * tenia el permiso. {@code INCUMPLIMIENTO_RESOLVER} es el permiso del catalogo para esto (CU-25).
     */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<SalidaResolucionDescargo> resolverDescargo(
            UUID expedienteId, EntradaResolucionDescargo cuerpo) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());

        var salida = cu25.resolverDescargo(
                new CU25DeclararIncumplimiento.EntradaResolucion(
                        expedienteId, Boolean.TRUE.equals(cuerpo.getAceptado()), cuerpo.getResolucion()),
                sesion.actual());

        var respuesta = new SalidaResolucionDescargo();
        respuesta.setDescargoId(salida.descargoId());
        respuesta.setEstadoDelDescargo(
                SalidaResolucionDescargo.EstadoDelDescargoEnum.fromValue(salida.estadoDelDescargo()));
        respuesta.setEstadoDelExpediente(salida.estadoDelExpediente());
        return ResponseEntity.ok(respuesta);
    }

    /** H3.S6.M2 · el imputado apela el rechazo de su descargo. */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaApelacion> apelarDescargo(UUID expedienteId, EntradaApelacion cuerpo) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        var entrada = new ApelacionDelDescargo.EntradaApelacion(expedienteId, cuerpo.getArgumento());
        var salida = apelacion.apelar(entrada, sesion.actual());
        return ResponseEntity.status(salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(MapeoDeApelacion.salida(salida));
    }

    /** H3.S6.M2 · la apelacion la resuelve otra persona (cuatro ojos). */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<SalidaResolucionApelacion> resolverApelacion(
            UUID expedienteId, EntradaResolucionApelacion cuerpo) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        var entrada = new ApelacionDelDescargo.EntradaResolucionDeApelacion(
                expedienteId, Boolean.TRUE.equals(cuerpo.getAceptada()), cuerpo.getResolucion());
        return ResponseEntity.ok(MapeoDeApelacion.salida(apelacion.resolver(entrada, sesion.actual())));
    }

    /** F2.L2.M04 (P-03): el aval entre participantes se elimino; el fondo del grupo cubre esos casos. 410. */
    @Deprecated
    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaEjecucionAval> ejecutarAval(UUID expedienteId) {
        throw new OperacionRetirada(CodigoError.de(26, 8), "El aval entre participantes ya no existe.");
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaRestriccion> restringirDeudor(UUID expedienteId, EntradaRestriccion cuerpo) {
        Traza.marcarCasoDeUso("CU-27", expedienteId.toString());

        // H13.S1.M6: una restriccion no queda firme sobre una deuda que la persona esta reclamando.
        reclamos.exigirQueNoFrene(expedienteId, 27, sesion.actual());
        var salida = cu27.restringir(
                new CU27RestringirDeudor.EntradaRestriccion(
                        expedienteId,
                        cuerpo.getNivel().getValue(),
                        cuerpo.getMotivo(),
                        Optional.ofNullable(cuerpo.getDuracionDias()).map(Duration::ofDays)),
                sesion.actual());

        var respuesta = new SalidaRestriccion();
        respuesta.setRestriccionId(salida.restriccionId());
        respuesta.setNivel(salida.nivel());
        respuesta.setVigenteHasta(salida.vigenteHasta());
        respuesta.setEsNueva(salida.esNueva());

        var estado = salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<SalidaReemplazo> proponerReemplazo(UUID expedienteId, EntradaReemplazo cuerpo) {
        Traza.marcarCasoDeUso("CU-66", expedienteId.toString());

        var salida = cu66.proponer(
                new CU66ReemplazarParticipante.EntradaReemplazo(
                        expedienteId,
                        cuerpo.getCupoId(),
                        cuerpo.getEntranteId(),
                        MapeoDeGarantia.dinero(cuerpo.getDeudaQueAsumeElEntrante()),
                        Boolean.TRUE.equals(cuerpo.getConservaOrdenDeTurno())),
                sesion.actual());

        var estado = salida.esNuevo() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(MapeoDeReemplazo.salida(salida));
    }
}
