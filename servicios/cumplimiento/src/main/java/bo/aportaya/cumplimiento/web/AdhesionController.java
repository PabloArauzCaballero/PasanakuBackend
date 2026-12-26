package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.CU02ConfirmarSegundaRevision;
import bo.aportaya.cumplimiento.aplicacion.CU02ElevarDiligencia;
import bo.aportaya.cumplimiento.aplicacion.CU03DeclararPep;
import bo.aportaya.cumplimiento.aplicacion.CU05AceptarContrato;
import bo.aportaya.cumplimiento.aplicacion.CU05ConsultarContratosVigentes;
import bo.aportaya.cumplimiento.dominio.ClasificacionPep;
import bo.aportaya.cumplimiento.web.generado.modelo.ContratoVigente;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaAceptacion;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaDiligencia;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaPep;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaAceptacion;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaDiligencia;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaDiligenciaLimitesNuevosInner;
import bo.aportaya.cumplimiento.web.generado.modelo.SalidaPep;
import bo.aportaya.plataforma.dominio.ClaveIdempotencia;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * La parte de {@code /cumplimiento} que atiende la adhesion y la diligencia.
 *
 * <p>No es un {@code @RestController} propio: {@link CumplimientoController} implementa
 * la interfaz generada —el generador agrupa las siete operaciones bajo
 * {@code /cumplimiento}, y dos controladores registrarian dos veces cada mapeo—. Esta
 * clase es a donde delega, para que ningun archivo cargue con las siete.
 */
final class AdhesionController {

    private final CU02ElevarDiligencia cu02;
    private final CU02ConfirmarSegundaRevision cu02Segunda;
    private final CU03DeclararPep cu03;
    private final CU05AceptarContrato cu05;
    private final CU05ConsultarContratosVigentes vigentes;
    private final SesionDeLaPeticion sesion;
    private final HttpServletRequest peticion;

    /**
     * El proceso con el que corre la consulta publica de contratos. Es el mismo patron
     * que el alta en identidad: una ruta sin sesion necesita igual un contexto, porque
     * sin el no hay politicas de fila que aplicar — y «sin contexto» no puede
     * significar «sin politicas».
     */
    private static final UUID PROCESO_DE_CONSULTA_PUBLICA = UUID.fromString("00000000-0000-4000-8000-000000000005");

    AdhesionController(
            CU02ElevarDiligencia cu02,
            CU02ConfirmarSegundaRevision cu02Segunda,
            CU03DeclararPep cu03,
            CU05AceptarContrato cu05,
            CU05ConsultarContratosVigentes vigentes,
            SesionDeLaPeticion sesion,
            HttpServletRequest peticion) {
        this.cu02 = cu02;
        this.cu02Segunda = cu02Segunda;
        this.cu03 = cu03;
        this.cu05 = cu05;
        this.vigentes = vigentes;
        this.sesion = sesion;
        this.peticion = peticion;
    }

    ResponseEntity<List<ContratoVigente>> listarContratosVigentes() {
        Traza.marcarCasoDeUso("CU-05", "contratos-vigentes");

        var publicados = vigentes.ejecutar(ContextoSesion.deSistema(
                PROCESO_DE_CONSULTA_PUBLICA, new bo.aportaya.plataforma.dominio.Traza(Traza.actual())));

        return ResponseEntity.ok(publicados.stream()
                .map(c -> {
                    var salida = new ContratoVigente();
                    salida.setId(c.id());
                    salida.setCodigo(c.codigo());
                    salida.setVersion((int) c.version());
                    salida.setTipo(ContratoVigente.TipoEnum.fromValue(c.tipo()));
                    salida.setUrlDocumento(c.urlDocumento());
                    salida.setHashDocumento(c.hashDocumento());
                    salida.setVigenteDesde(c.vigenteDesde());
                    // Ausentes mientras el registro ante ASFI no se haya obtenido: un
                    // numero de registro inventado es peor que no tenerlo.
                    c.numeroRegistro().ifPresent(salida::setNumeroRegistro);
                    c.fechaRegistro().ifPresent(salida::setFechaRegistro);
                    return salida;
                })
                .toList());
    }

    /**
     * H13.S1.M2 · Cada quien declara y acepta lo suyo. El rol correcto sobre lo ajeno sigue
     * siendo acceso indebido (90.1.2). La negativa es la generica de siempre (403 AP-SEG-01):
     * no dice si el otro usuario existe ni que permiso faltaria.
     */
    private void soloElPropio(UUID usuarioId) {
        if (!usuarioId.equals(sesion.actual().usuarioId())) {
            throw new org.springframework.security.access.AccessDeniedException("no es el titular");
        }
    }

    ResponseEntity<SalidaAceptacion> aceptarContrato(UUID contratoId, EntradaAceptacion cuerpo) {
        soloElPropio(cuerpo.getUsuarioId());
        Traza.marcarCasoDeUso("CU-05", cuerpo.getUsuarioId().toString());

        // La IP y el dispositivo salen de la peticion, no del cuerpo: son la evidencia
        // del acto, y una evidencia que declara quien la firma no prueba nada.
        var salida = cu05.ejecutar(
                new CU05AceptarContrato.EntradaAceptacion(
                        cuerpo.getUsuarioId(),
                        contratoId,
                        cuerpo.getVersion(),
                        Optional.ofNullable(cuerpo.getTokenFirma()),
                        Optional.ofNullable(peticion.getRemoteAddr()),
                        Optional.empty(),
                        cuerpo.getConsentimientos()),
                sesion.actual());

        var respuesta = new SalidaAceptacion();
        respuesta.setAceptacionId(salida.aceptacionId());
        respuesta.setHashEvidencia(salida.hashEvidencia());
        respuesta.setAceptadoEn(salida.aceptadoEn());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    ResponseEntity<SalidaPep> declararPep(UUID usuarioId, EntradaPep cuerpo) {
        // D4: lo ajeno en CU-03 es un 404 (como si no existiera), no un 403.
        if (!usuarioId.equals(sesion.actual().usuarioId())) {
            throw new bo.aportaya.cumplimiento.aplicacion.RecursoAjeno();
        }
        Traza.marcarCasoDeUso("CU-03", usuarioId.toString());

        var salida = cu03.ejecutar(
                new CU03DeclararPep.EntradaDeclaracion(
                        usuarioId,
                        Boolean.TRUE.equals(cuerpo.getEsPep()),
                        Optional.ofNullable(cuerpo.getTipoPep()).map(t -> t.getValue()),
                        Optional.ofNullable(cuerpo.getCargo()),
                        Optional.ofNullable(cuerpo.getInstitucion()),
                        Optional.ofNullable(cuerpo.getBeneficiariosFinales()).orElse(List.of()).stream()
                                .map(b -> new ClasificacionPep.BeneficiarioFinal(
                                        b.getNombre(),
                                        b.getDocumento(),
                                        Boolean.TRUE.equals(b.getEsPep()),
                                        Optional.ofNullable(b.getTipoPep())
                                                .map(t -> ClasificacionPep.TipoPep.valueOf(t.getValue()))))
                                .toList()),
                sesion.actual());

        var respuesta = new SalidaPep();
        respuesta.setDeclaracionId(salida.declaracionId());
        respuesta.setExigeDiligenciaReforzada(salida.exigeDiligenciaReforzada());
        respuesta.setNivelRiesgo(SalidaPep.NivelRiesgoEnum.fromValue(salida.nivelRiesgo()));
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    ResponseEntity<SalidaDiligencia> elevarDiligencia(UUID idempotencyKey, UUID usuarioId, EntradaDiligencia cuerpo) {
        Traza.marcarCasoDeUso("CU-02", usuarioId.toString());

        var salida = cu02.ejecutar(
                new CU02ElevarDiligencia.EntradaDiligencia(
                        new ClaveIdempotencia(idempotencyKey.toString()),
                        usuarioId,
                        cuerpo.getNivelDestino().getValue(),
                        cuerpo.getDocumentos().stream().map(d -> d.getTipo()).toList()),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(aSalida(salida));
    }

    // R-UIF-10: la segunda revision del PEP la da otra persona; las dos firmas salen del token.
    ResponseEntity<SalidaDiligencia> confirmarSegundaRevision(UUID diligenciaId) {
        Traza.marcarCasoDeUso("CU-02", diligenciaId.toString());
        var salida = cu02Segunda.ejecutar(diligenciaId, sesion.actual());
        return ResponseEntity.ok(aSalida(salida));
    }

    private static SalidaDiligencia aSalida(CU02ElevarDiligencia.SalidaDiligencia salida) {
        var respuesta = new SalidaDiligencia();
        respuesta.setDiligenciaId(salida.diligenciaId());
        respuesta.setEstado(SalidaDiligencia.EstadoEnum.fromValue(salida.estado()));
        respuesta.setFaltantes(salida.faltantes());
        respuesta.setLimitesNuevos(salida.limitesNuevos().stream()
                .map(t -> {
                    var limite = new SalidaDiligenciaLimitesNuevosInner();
                    limite.setConcepto(t.concepto());
                    limite.setMonto(t.monto());
                    limite.setMoneda(SalidaDiligenciaLimitesNuevosInner.MonedaEnum.fromValue(t.moneda()));
                    limite.setVentana(t.ventana());
                    return limite;
                })
                .toList());
        return respuesta;
    }
}
