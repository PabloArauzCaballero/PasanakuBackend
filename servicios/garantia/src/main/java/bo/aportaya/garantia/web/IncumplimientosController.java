package bo.aportaya.garantia.web;

import bo.aportaya.garantia.aplicacion.AdministradorDelGrupo;
import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo;
import bo.aportaya.garantia.aplicacion.AvisarDeNuevo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor;
import bo.aportaya.garantia.aplicacion.CU66ReemplazarParticipante;
import bo.aportaya.garantia.aplicacion.ConsultarAtrasosDelGrupo;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente;
import bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes;
import bo.aportaya.garantia.aplicacion.DeclararConLaObligacionDeSuDueno;
import bo.aportaya.garantia.aplicacion.ReclamosEnCurso;
import bo.aportaya.garantia.web.generado.IncumplimientosApi;
import bo.aportaya.garantia.web.generado.modelo.AtrasosDelGrupo;
import bo.aportaya.garantia.web.generado.modelo.EntradaApelacion;
import bo.aportaya.garantia.web.generado.modelo.EntradaDeclaracion;
import bo.aportaya.garantia.web.generado.modelo.EntradaDescargo;
import bo.aportaya.garantia.web.generado.modelo.EntradaReemplazo;
import bo.aportaya.garantia.web.generado.modelo.EntradaResolucionApelacion;
import bo.aportaya.garantia.web.generado.modelo.EntradaResolucionDescargo;
import bo.aportaya.garantia.web.generado.modelo.EntradaRestriccion;
import bo.aportaya.garantia.web.generado.modelo.MiExpediente;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeApelacionesPendientes;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeDescargosPendientes;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeExpedientesSinAviso;
import bo.aportaya.garantia.web.generado.modelo.PaginaDeMisExpedientes;
import bo.aportaya.garantia.web.generado.modelo.SalidaApelacion;
import bo.aportaya.garantia.web.generado.modelo.SalidaAviso;
import bo.aportaya.garantia.web.generado.modelo.SalidaDeclaracion;
import bo.aportaya.garantia.web.generado.modelo.SalidaDescargo;
import bo.aportaya.garantia.web.generado.modelo.SalidaEjecucionAval;
import bo.aportaya.garantia.web.generado.modelo.SalidaReemplazo;
import bo.aportaya.garantia.web.generado.modelo.SalidaResolucionApelacion;
import bo.aportaya.garantia.web.generado.modelo.SalidaResolucionDescargo;
import bo.aportaya.garantia.web.generado.modelo.SalidaRestriccion;
import bo.aportaya.garantia.web.generado.modelo.VistaDeExpediente;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** Las paginas de {@code /incumplimientos}: el debido proceso (declarar, descargar, resolver y recien despues cubrir). */
@RestController
public class IncumplimientosController implements IncumplimientosApi {

    private final CU25DeclararIncumplimiento cu25;
    private final ConsultarExpediente lectura;
    private final ApelacionDelDescargo apelacion;
    private final ConsultarMisExpedientes mios;
    private final CU27RestringirDeudor cu27;
    private final CU66ReemplazarParticipante cu66;
    private final ReclamosEnCurso reclamos;
    private final DeclararConLaObligacionDeSuDueno declarador;
    private final SesionDeLaPeticion sesion;
    private final AdministradorDelGrupo administrador;
    private final AvisarDeNuevo avisarDeNuevo;
    private final ObjectProvider<ConsultarAtrasosDelGrupo> atrasos;

    public IncumplimientosController(
            CU25DeclararIncumplimiento cu25,
            ConsultarExpediente lectura,
            ApelacionDelDescargo apelacion,
            ConsultarMisExpedientes mios,
            CU27RestringirDeudor cu27,
            CU66ReemplazarParticipante cu66,
            ReclamosEnCurso reclamos,
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarAtrasosDelGrupo> atrasos,
            DeclararConLaObligacionDeSuDueno declarador,
            AdministradorDelGrupo administrador,
            AvisarDeNuevo avisarDeNuevo) {
        this.cu25 = cu25;
        this.lectura = lectura;
        this.apelacion = apelacion;
        this.mios = mios;
        this.cu27 = cu27;
        this.cu66 = cu66;
        this.reclamos = reclamos;
        this.sesion = sesion;
        this.atrasos = atrasos;
        this.declarador = declarador;
        this.administrador = administrador;
        this.avisarDeNuevo = avisarDeNuevo;
    }

    @Override
    @Permiso("SERVICIO_TRANSPARENCIA")
    public ResponseEntity<AtrasosDelGrupo> consultarAtrasosDelGrupo(UUID grupoId) {
        return ResponseEntity.ok(VistaDeAtrasos.de(atrasos, grupoId, sesion.comoServicio("SERVICIO_TRANSPARENCIA")));
    }

    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<SalidaDeclaracion> declararIncumplimiento(UUID idempotencyKey, EntradaDeclaracion cuerpo) {
        Traza.marcarCasoDeUso("CU-25", cuerpo.getCodigoExpediente());

        // dec9 lote5 (H3.S1.M1, garantia 5.0.0): el monto involucrado y los dias de mora los afirma aportes, no el
        // cliente.
        var salida = declarador.declarar(MapeoDeDeclaracion.de(cuerpo), sesion.actual());

        return ResponseEntity.status(salida.esNuevo() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(new SalidaDeclaracion(
                        salida.expedienteId(),
                        salida.codigoExpediente(),
                        salida.estado(),
                        salida.puedeDescargarHasta(),
                        salida.esNuevo()));
    }

    /** Condicion 66 · lo que se le imputa a quien pregunta. Una cuenta suspendida tambien se defiende (CU-134). */
    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<PaginaDeMisExpedientes> listarMisExpedientes(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-25", "mis-expedientes");
        var p = mios.listar(pagina, limite, sesion.actual());
        return ResponseEntity.ok(new PaginaDeMisExpedientes(
                p.items().stream().map(MapeoDeMisExpedientes::de).toList(), pagina, limite, p.total()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<MiExpediente> consultarMiExpediente(UUID expedienteId) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        return ResponseEntity.ok(MapeoDeMisExpedientes.de(mios.uno(expedienteId, sesion.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
    public ResponseEntity<SalidaDescargo> presentarDescargo(UUID expedienteId, EntradaDescargo cuerpo) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());

        var salida = cu25.presentarDescargo(
                new CU25DeclararIncumplimiento.EntradaDescargo(
                        expedienteId, cuerpo.getArgumento(), cuerpo.getEvidenciasJson()),
                sesion.actual());

        return ResponseEntity.status(salida.esNuevo() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(new SalidaDescargo(salida.descargoId(), salida.estado(), salida.esNuevo()));
    }

    /** P-12 · la cola de Cumplimiento: descargos presentados que nadie resolvio. Paginado, del mas antiguo al mas nuevo. */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<PaginaDeDescargosPendientes> listarDescargosPendientes(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-25", "descargos-pendientes");
        var resultado = lectura.pendientes(pagina, limite, sesion.actual(), OrigenDeLaPeticion.ip());
        return ResponseEntity.ok(MapeoDeExpediente.pendientes(resultado, pagina, limite));
    }

    /** H3.S6.M2 · las apelaciones que esperan respuesta: la mas antigua primero. */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<PaginaDeApelacionesPendientes> listarApelacionesPendientes(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-25", "apelaciones-pendientes");
        var resultado = lectura.apelaciones(pagina, limite, sesion.actual(), OrigenDeLaPeticion.ip());
        return ResponseEntity.ok(MapeoDeApelacion.pendientes(resultado, pagina, limite));
    }

    /** R-GAR-21 · los abiertos sin constancia del aviso: los revisa una persona. */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<PaginaDeExpedientesSinAviso> listarExpedientesSinAviso(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-25", "sin-aviso");
        var resultado = lectura.sinAviso(pagina, limite, sesion.actual(), OrigenDeLaPeticion.ip());
        return ResponseEntity.ok(MapeoDeExpediente.sinAviso(resultado, pagina, limite));
    }

    /** R-GAR-21 · una persona de Riesgos pide avisar de nuevo: el plazo corre entero desde la constancia. */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<SalidaAviso> avisarDeNuevo(UUID expedienteId) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        boolean pedido = avisarDeNuevo.aPedido(expedienteId, sesion.actual());
        return ResponseEntity.ok(new SalidaAviso(expedienteId, pedido));
    }

    /** P-12 · el expediente con su descargo y su evidencia por referencia: lo que se lee antes de resolver (91.4). */
    @Override
    @Permiso("INCUMPLIMIENTO_RESOLVER")
    public ResponseEntity<VistaDeExpediente> consultarExpediente(UUID expedienteId) {
        Traza.marcarCasoDeUso("CU-25", expedienteId.toString());
        var v = lectura.expediente(expedienteId, sesion.actual(), OrigenDeLaPeticion.ip());
        return ResponseEntity.ok(MapeoDeExpediente.vista(v));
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

        return ResponseEntity.ok(new SalidaResolucionDescargo(
                salida.descargoId(),
                SalidaResolucionDescargo.EstadoDelDescargoEnum.fromValue(salida.estadoDelDescargo()),
                salida.estadoDelExpediente()));
    }

    /** H3.S6.M2 · el imputado apela el rechazo de su descargo. */
    @Override
    @Permiso("PARTICIPANTE")
    @PermitidoEnRestriccion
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
    @Permiso("SERVICIO_GARANTIA")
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
        // F1.L2.M01 (BOLA): el permiso global dice que el rol administra ALGUN grupo; el expediente es de UN grupo.
        administrador.exigirDelExpediente(expedienteId, sesion.actual());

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
