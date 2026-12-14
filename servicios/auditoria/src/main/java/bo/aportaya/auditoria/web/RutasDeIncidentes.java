package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.web.generado.PlataformaApi;
import bo.aportaya.auditoria.web.generado.modelo.EntradaAvanzarEtapaDeIncidente;
import bo.aportaya.auditoria.web.generado.modelo.EntradaDeclararIncidente;
import bo.aportaya.auditoria.web.generado.modelo.IncidenteOperativo;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * CU-159 · The incident routes of {@code /plataforma}, split from {@link PlataformaController} so each class stays
 * small. Translate and delegate: the stage rules live in the use case and the permission is checked here AND by the
 * gateway-independent {@code @Permiso} (rule 98.6.1).
 */
abstract class RutasDeIncidentes implements PlataformaApi {

    private final CU159GestionarIncidente cu159;
    private final SesionDeLaPeticion sesion;

    RutasDeIncidentes(CU159GestionarIncidente cu159, SesionDeLaPeticion sesion) {
        this.cu159 = cu159;
        this.sesion = sesion;
    }

    @Override
    @Permiso("INCIDENTE_GESTIONAR")
    public ResponseEntity<IncidenteOperativo> declararIncidente(UUID idempotencyKey, EntradaDeclararIncidente e) {
        Traza.marcarCasoDeUso("CU-159", "declarar");
        var nuevo = cu159.declarar(
                new CU159GestionarIncidente.Declarar(
                        e.getTitulo().trim(),
                        e.getSeveridad().getValue(),
                        e.getSistemaAfectado().trim(),
                        e.getDescripcion().trim(),
                        e.getImpactoUsuarios()),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDePlataforma.aContrato(nuevo));
    }

    @Override
    @Permiso("INCIDENTE_GESTIONAR")
    public ResponseEntity<IncidenteOperativo> avanzarEtapaDeIncidente(
            UUID idempotencyKey, UUID incidenteId, EntradaAvanzarEtapaDeIncidente e) {
        Traza.marcarCasoDeUso("CU-159", incidenteId.toString());
        var movido = cu159.avanzar(
                incidenteId,
                new CU159GestionarIncidente.Avanzar(
                        e.getDesde().getValue(),
                        e.getHacia().getValue(),
                        e.getNota().trim(),
                        Optional.ofNullable(e.getCausaRaiz()).map(String::trim),
                        Optional.ofNullable(e.getAccionesCorrectivas())
                                .map(String::trim)
                                .filter(s -> !s.isEmpty())),
                sesion.actual());
        return ResponseEntity.ok(MapeoDePlataforma.aContrato(movido));
    }
}
