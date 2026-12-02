package bo.aportaya.grupos.web;

import bo.aportaya.grupos.web.generado.TurnosApi;
import bo.aportaya.grupos.web.generado.modelo.EntradaPermuta;
import bo.aportaya.grupos.web.generado.modelo.SalidaPermuta;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * La pagina de {@code /turnos}: permutar dos turnos, RETIRADA (ADR-059, decision del usuario 2026-12-01/02).
 *
 * <p>El orden de cobro se fija por la calificacion al iniciar el grupo (CU-137) y es INAMOVIBLE: sin permutas ni
 * subastas. La ruta responde 410 {@code AP-CU62-06} sin efecto y sin preguntarle nada a nadie, para todos los grupos
 * (tambien los que se sortearon antes: su orden se conserva tal cual). Sigue publicada mientras la app la suelta
 * (regla 98.1.3); {@code CU62Permutar} y la tabla {@code solicitud_permuta} quedan hasta la contraccion.
 */
@RestController
public class TurnosController implements TurnosApi {

    @Override
    @Deprecated(since = "2026-12-02")
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaPermuta> solicitarPermuta(UUID idempotencyKey, EntradaPermuta cuerpo) {
        Traza.marcarCasoDeUso("CU-62", "retirado");
        throw OperacionesRetiradas.permuta();
    }
}
