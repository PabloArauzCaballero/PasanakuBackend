package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU09DecidirRecuperacionAsistida;
import bo.aportaya.identidad.web.generado.RecuperacionesAsistidasApi;
import bo.aportaya.identidad.web.generado.modelo.EntradaDecisionDeRecuperacion;
import bo.aportaya.identidad.web.generado.modelo.RecuperacionAsistida;
import bo.aportaya.identidad.web.generado.modelo.SalidaRecuperacionesAsistidas;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.validation.ConstraintViolationException;
import java.time.OffsetDateTime;
import java.util.Set;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code /recuperaciones-asistidas*} (CU-09 §4b): la bandeja del equipo. Verificar y aprobar son dos permisos incompatibles
 * entre si, cada uno con segundo factor. Traduce y delega.
 */
@RestController
public class RecuperacionesAsistidasController implements RecuperacionesAsistidasApi {

    private static final Set<String> CARAS = Set.of("ANVERSO", "REVERSO", "SELFIE");

    private final CU09DecidirRecuperacionAsistida decision;
    private final SesionDeLaPeticion sesion;

    public RecuperacionesAsistidasController(CU09DecidirRecuperacionAsistida decision, SesionDeLaPeticion sesion) {
        this.decision = decision;
        this.sesion = sesion;
    }

    @Override
    @Permiso("RECUPERACION_PERSONA_VERIFICAR")
    @PermisoAlternativo("RECUPERACION_PERSONA_APROBAR")
    public ResponseEntity<SalidaRecuperacionesAsistidas> listarRecuperacionesAsistidas(
            String estado, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        return ResponseEntity.ok(decision.listar(
                estado, limite == null ? 25 : limite, antesDe, antesDeId, sesion.actual(), OrigenDeLaPeticion.ip()));
    }

    @Override
    @Permiso("RECUPERACION_PERSONA_VERIFICAR")
    @PermisoAlternativo("RECUPERACION_PERSONA_APROBAR")
    public ResponseEntity<Resource> verFotoDeRecuperacionAsistida(UUID id, String cara) {
        if (!CARAS.contains(cara)) {
            throw new ConstraintViolationException("cara desconocida", Set.of());
        }
        var foto = decision.foto(id, cara, sesion.actual(), OrigenDeLaPeticion.ip());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(
                        foto.tipoMime() == null ? "application/octet-stream" : foto.tipoMime()))
                .contentLength(foto.bytes())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new InputStreamResource(foto.datos()));
    }

    @Override
    @Permiso("RECUPERACION_PERSONA_VERIFICAR")
    public ResponseEntity<RecuperacionAsistida> verificarRecuperacionAsistida(
            UUID id, EntradaDecisionDeRecuperacion cuerpo) {
        Traza.marcarCasoDeUso("CU-09", id.toString());
        return ResponseEntity.ok(decision.verificar(
                id,
                cuerpo.getMotivo(),
                Boolean.TRUE.equals(cuerpo.getComprobadaEnVivo()),
                cuerpo.getEvidenciaMfa(),
                sesion.actual()));
    }

    @Override
    @Permiso("RECUPERACION_PERSONA_APROBAR")
    public ResponseEntity<RecuperacionAsistida> aprobarRecuperacionAsistida(
            UUID id, EntradaDecisionDeRecuperacion cuerpo) {
        Traza.marcarCasoDeUso("CU-09", id.toString());
        return ResponseEntity.ok(decision.aprobar(
                id,
                cuerpo.getMotivo(),
                Boolean.TRUE.equals(cuerpo.getComprobadaEnVivo()),
                cuerpo.getEvidenciaMfa(),
                sesion.actual()));
    }

    @Override
    @Permiso("RECUPERACION_PERSONA_APROBAR")
    public ResponseEntity<RecuperacionAsistida> reabrirRecuperacionAsistida(
            UUID id, EntradaDecisionDeRecuperacion cuerpo) {
        Traza.marcarCasoDeUso("CU-09", id.toString());
        return ResponseEntity.ok(decision.reabrir(
                id,
                cuerpo.getMotivo(),
                Boolean.TRUE.equals(cuerpo.getComprobadaEnVivo()),
                cuerpo.getEvidenciaMfa(),
                sesion.actual()));
    }

    @Override
    @Permiso("RECUPERACION_PERSONA_VERIFICAR")
    @PermisoAlternativo("RECUPERACION_PERSONA_APROBAR")
    public ResponseEntity<RecuperacionAsistida> rechazarRecuperacionAsistida(
            UUID id, EntradaDecisionDeRecuperacion cuerpo) {
        Traza.marcarCasoDeUso("CU-09", id.toString());
        return ResponseEntity.ok(decision.rechazar(id, cuerpo.getMotivo(), sesion.actual()));
    }
}
