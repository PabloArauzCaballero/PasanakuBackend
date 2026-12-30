package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134ExportarPadron;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.aplicacion.ConsultarContactoEnGrupo;
import bo.aportaya.identidad.web.generado.IdentidadApi;
import bo.aportaya.identidad.web.generado.modelo.ContactoEnGrupo;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/**
 * Perfil del integrante (2026-10-21): el telefono de alguien, solo para quien comparte su grupo. Vive bajo
 * {@code /identidad} (prefijo reservado de este servicio en scripts/modelo.py) y por eso es parte de {@link IdentidadApi},
 * que atiende {@link IdentidadController}; queda en su propia clase.
 */
abstract class RutasDeContactoEnGrupo extends RutasDelPadron {

    private final ConsultarContactoEnGrupo contactos;
    private final SesionDeLaPeticion sesion;

    protected RutasDeContactoEnGrupo(
            ConsultarContactoEnGrupo contactos,
            SesionDeLaPeticion sesion,
            CU134ConsultarParticipante consulta,
            CU134GestionarMedida medidas,
            CU134LiberarEntrega liberacion,
            CU134ExplicarMedida textos,
            CU134ResolverApelacion apelaciones,
            CU134ExportarPadron padron,
            HttpServletRequest peticion) {
        super(consulta, medidas, liberacion, textos, apelaciones, padron, sesion, peticion);
        this.contactos = contactos;
        this.sesion = sesion;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ContactoEnGrupo> consultarContactoEnGrupo(UUID grupoId, UUID usuarioId) {
        Traza.marcarCasoDeUso("CU-69", grupoId.toString());
        return ResponseEntity.ok(
                new ContactoEnGrupo(contactos.ejecutar(grupoId, usuarioId, sesion.actual(), OrigenDeLaPeticion.ip())));
    }
}
