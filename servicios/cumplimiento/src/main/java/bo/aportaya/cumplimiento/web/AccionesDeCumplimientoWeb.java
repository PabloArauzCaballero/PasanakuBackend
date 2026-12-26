package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.AccionesDeCumplimiento;
import bo.aportaya.cumplimiento.aplicacion.CU45AtenderRequerimiento.EntradaRequerimiento;
import bo.aportaya.cumplimiento.aplicacion.CU56EjecutarPruebaDeContinuidad.EntradaPrueba;
import bo.aportaya.cumplimiento.aplicacion.CU94ElevarAlComite.Asunto;
import bo.aportaya.cumplimiento.aplicacion.CU94ElevarAlComite.Compromiso;
import bo.aportaya.cumplimiento.aplicacion.CU94ElevarAlComite.EntradaSesion;
import bo.aportaya.cumplimiento.aplicacion.SalidaReporte;
import bo.aportaya.cumplimiento.dominio.QuorumDeComite;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaEnvioReporte;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaGeneracionReporte;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaPruebaDeContinuidad;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaRequerimientoDeAutoridad;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaRespuestaRequerimiento;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaSesionDeComite;
import bo.aportaya.cumplimiento.web.generado.modelo.PlanDeContinuidad;
import bo.aportaya.cumplimiento.web.generado.modelo.RespuestaPreparada;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaActaDeComite;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaPruebaDeContinuidad;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaReporteRegulatorio;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaRequerimientoDeAutoridad;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * Traduce las acciones de cumplimiento del backoffice (carril A · H9) al contrato: 201 si es nuevo, 200 si
 * era un reintento. Ningun actor viaja en el cuerpo: lo pone la sesion en {@link AccionesDeCumplimiento}.
 */
@Component
class AccionesDeCumplimientoWeb {

    private final AccionesDeCumplimiento acciones;
    private final SesionDeLaPeticion sesion;

    AccionesDeCumplimientoWeb(AccionesDeCumplimiento acciones, SesionDeLaPeticion sesion) {
        this.acciones = acciones;
        this.sesion = sesion;
    }

    ResponseEntity<SalidaReporteRegulatorio> generar(EntradaGeneracionReporte cuerpo) {
        Traza.marcarCasoDeUso("CU-43", cuerpo.getPeriodo());
        var r = acciones.generarReporte(
                cuerpo.getPeriodo(),
                cuerpo.getCatalogoCodigo(),
                cuerpo.getFormulario().getValue(),
                sesion.actual());
        return estado(r.esNuevo(), reporte(r.salida()));
    }

    ResponseEntity<SalidaReporteRegulatorio> enviar(EntradaEnvioReporte cuerpo) {
        Traza.marcarCasoDeUso("CU-43", cuerpo.getPeriodo());
        var r = acciones.aprobarYEnviar(
                cuerpo.getPeriodo(),
                cuerpo.getCatalogoCodigo(),
                cuerpo.getCanal().getValue(),
                cuerpo.getNumeroConstancia(),
                cuerpo.getAceptadoPorElOrganismo(),
                cuerpo.getReintentos(),
                sesion.actual());
        return estado(r.esNuevo(), reporte(r.salida()));
    }

    ResponseEntity<SalidaRequerimientoDeAutoridad> registrar(EntradaRequerimientoDeAutoridad cuerpo) {
        Traza.marcarCasoDeUso("CU-45", "registro");
        var r = acciones.registrarRequerimiento(
                new EntradaRequerimiento(
                        cuerpo.getAutoridad().getValue(),
                        cuerpo.getNumeroOficio(),
                        cuerpo.getPlazoRespuesta(),
                        cuerpo.getUsuarioAfectadoId(),
                        cuerpo.getAlcance(),
                        cuerpo.getDocumentoUrl(),
                        cuerpo.getHashDocumento(),
                        cuerpo.getExigeBloqueoDeSaldo()),
                sesion.actual());
        return estado(r.esNuevo(), requerimiento(r.salida()));
    }

    ResponseEntity<SalidaRequerimientoDeAutoridad> preparar(
            UUID requerimientoId, EntradaRespuestaRequerimiento cuerpo) {
        Traza.marcarCasoDeUso("CU-45", requerimientoId.toString());
        var r = acciones.prepararRespuesta(requerimientoId, cuerpo.getRespuestaUrl(), sesion.actual());
        return estado(r.esNuevo(), requerimiento(r.salida()));
    }

    ResponseEntity<SalidaRequerimientoDeAutoridad> aprobar(UUID requerimientoId, EntradaRespuestaRequerimiento cuerpo) {
        Traza.marcarCasoDeUso("CU-45", requerimientoId.toString());
        var r = acciones.aprobarRespuesta(requerimientoId, cuerpo.getRespuestaUrl(), sesion.actual());
        return estado(r.esNuevo(), requerimiento(r.salida()));
    }

    ResponseEntity<RespuestaPreparada> respuestaPreparada(UUID requerimientoId) {
        Traza.marcarCasoDeUso("CU-45", requerimientoId.toString());
        var ctx = sesion.actual();
        var o = acciones.respuestaPreparada(requerimientoId, ctx);
        return ResponseEntity.ok(new RespuestaPreparada()
                .requerimientoId(o.id())
                .autoridad(RespuestaPreparada.AutoridadEnum.fromValue(o.autoridad()))
                .numeroOficio(o.numeroOficio())
                .plazoRespuesta(o.plazoRespuesta())
                .alcance(o.alcance())
                .documentoUrl(o.documentoUrl())
                .respuestaUrl(o.respuestaUrl())
                .preparadaPor(o.preparadaPor())
                .preparadaEn(o.preparadaEn())
                .laPreparoQuienConsulta(ctx.usuarioId().equals(o.preparadaPor())));
    }

    ResponseEntity<List<PlanDeContinuidad>> planes() {
        Traza.marcarCasoDeUso("CU-56", "planes");
        return ResponseEntity.ok(acciones.planesDeContinuidad(sesion.actual()).stream()
                .map(p -> new PlanDeContinuidad()
                        .planId(p.id())
                        .proceso(p.proceso())
                        .rtoMinutos(p.rtoMinutos())
                        .rpoMinutos(p.rpoMinutos())
                        .proximaPrueba(p.proximaPrueba()))
                .toList());
    }

    ResponseEntity<SalidaPruebaDeContinuidad> registrarPrueba(EntradaPruebaDeContinuidad cuerpo) {
        Traza.marcarCasoDeUso("CU-56", cuerpo.getPlanContinuidadId().toString());
        var r = acciones.registrarPrueba(
                new EntradaPrueba(
                        cuerpo.getPlanContinuidadId(),
                        cuerpo.getTipo().getValue(),
                        cuerpo.getFecha(),
                        cuerpo.getEjecutadaPor(),
                        cuerpo.getActaComiteId(),
                        cuerpo.getRtoObtenido(),
                        cuerpo.getRpoObtenido(),
                        cuerpo.getEvidenciaUrl(),
                        cuerpo.getImpactoEnClientes(),
                        cuerpo.getPerdidaCuantificada(),
                        cuerpo.getMoneda() == null ? null : cuerpo.getMoneda().getValue()),
                sesion.actual());
        var p = r.salida();
        var salida = new SalidaPruebaDeContinuidad();
        salida.setPruebaId(p.pruebaId());
        salida.setRtoObtenido(p.rtoObtenido());
        salida.setRpoObtenido(p.rpoObtenido());
        salida.setResultado(SalidaPruebaDeContinuidad.ResultadoEnum.fromValue(p.resultado()));
        salida.setPlanAccionId(p.planAccionId());
        return estado(r.esNuevo(), salida);
    }

    ResponseEntity<SalidaActaDeComite> sesionar(EntradaSesionDeComite cuerpo) {
        Traza.marcarCasoDeUso("CU-94", cuerpo.getNumeroDeActa());
        var asuntos = cuerpo.getAsuntos().stream()
                .map(a -> new Asunto(
                        a.getReferenciaTipo(),
                        a.getReferenciaId(),
                        a.getResumen(),
                        a.getDecision().getValue(),
                        a.getFundamento(),
                        a.getCompromisos() == null
                                ? List.<Compromiso>of()
                                : a.getCompromisos().stream()
                                        .map(c -> new Compromiso(
                                                c.getDescripcion(), c.getResponsableId(), c.getFechaLimite()))
                                        .toList()))
                .toList();
        var asistentes = cuerpo.getAsistentes().stream()
                .map(a -> new QuorumDeComite.Asistente(a.getUsuarioId(), a.getRol()))
                .toList();
        var votos = cuerpo.getVotos().stream()
                .map(v -> new QuorumDeComite.Voto(
                        v.getAsunto(), v.getUsuarioId(), v.getVoto().getValue(), v.getMotivoAbstencion()))
                .toList();
        Map<Integer, Set<UUID>> interesados = new HashMap<>();
        if (cuerpo.getInteresados() != null) {
            cuerpo.getInteresados().forEach(i -> interesados
                    .computeIfAbsent(i.getAsunto(), k -> new java.util.HashSet<>())
                    .addAll(i.getUsuariosIds()));
        }
        var entrada = new EntradaSesion(
                cuerpo.getComiteTipo(),
                cuerpo.getNumeroDeActa(),
                cuerpo.getFechaSesion(),
                asistentes,
                votos,
                interesados,
                asuntos,
                aJson(asistentes.stream()
                        .map(a -> Map.of("usuarioId", a.usuarioId().toString(), "rol", a.rol()))
                        .toList()),
                aJson(asuntos.stream().map(Asunto::resumen).toList()),
                aJson(IntStream.range(0, asuntos.size())
                        .mapToObj(i -> decision(i, asuntos.get(i)))
                        .toList()),
                cuerpo.getHashDocumento());
        var r = acciones.sesionarComite(entrada, sesion.actual());
        var s = r.salida();
        var salida = new SalidaActaDeComite();
        salida.setActaId(s.actaId());
        salida.setQuorumAlcanzado(s.quorumAlcanzado());
        salida.setComposicionCompleta(s.composicionCompleta());
        salida.setAsuntosResueltos(s.asuntosResueltos());
        salida.setAsuntosPospuestos(s.asuntosPospuestos());
        salida.setProximaSesionLimite(s.proximaSesionLimite());
        return estado(r.esNuevo(), salida);
    }

    private static Map<String, Object> decision(int indice, Asunto a) {
        var m = new LinkedHashMap<String, Object>();
        m.put("asunto", indice);
        m.put("referenciaTipo", a.referenciaTipo());
        m.put("decision", a.decision());
        m.put("compromisos", a.compromisos().size());
        return m;
    }

    private static String aJson(Object valor) {
        try {
            return JSON.writeValueAsString(valor);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("No se pudo serializar la sesion del comite", e);
        }
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    private static SalidaReporteRegulatorio reporte(SalidaReporte r) {
        var salida = new SalidaReporteRegulatorio();
        salida.setReporteId(r.reporteId());
        salida.setCantidadRegistros(r.cantidadRegistros());
        salida.setReporteEnCero(r.reporteEnCero());
        salida.setHashArchivo(r.hashArchivo());
        salida.setFueraDePlazo(r.fueraDePlazo());
        salida.setSinDeclaracion(r.sinDeclaracion());
        return salida;
    }

    private static SalidaRequerimientoDeAutoridad requerimiento(UUID id) {
        var salida = new SalidaRequerimientoDeAutoridad();
        salida.setRequerimientoId(id);
        return salida;
    }

    private static <T> ResponseEntity<T> estado(boolean esNuevo, T cuerpo) {
        return ResponseEntity.status(esNuevo ? HttpStatus.CREATED : HttpStatus.OK)
                .body(cuerpo);
    }
}
