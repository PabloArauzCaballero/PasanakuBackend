package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU68AceptarIngreso;
import bo.aportaya.grupos.aplicacion.CU69EnlaceDeGrupo;
import bo.aportaya.grupos.aplicacion.CU69Invitar;
import bo.aportaya.grupos.aplicacion.CanjearInvitacion;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.ElegibilidadParaSubasta;
import bo.aportaya.grupos.web.generado.modelo.EntradaTraspasoPorSubasta;
import bo.aportaya.grupos.web.generado.modelo.SalidaTraspasoPorSubasta;
import bo.aportaya.grupos.web.generado.modelo.SubastabilidadDelCupo;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/**
 * CU-64 por subasta, RETIRADO (ADR-059, decision del usuario 2026-12-01/02): el orden de cobro es inamovible despues
 * de iniciar el grupo, sin permutas ni subastas. {@code entregas} ya retiro la subasta de su lado
 * ({@code EntregasController}, AP-CU130-10 y la subasta de cupo); aca las tres rutas que le servian responden 410
 * {@code AP-CU64-07} sin efecto. Siguen publicadas mientras sus consumidores las sueltan (regla 98.1.3);
 * {@code CU64TraspasoPorSubasta} queda hasta la contraccion. El traspaso ORDINARIO de cupo (CU-64) no cambia.
 */
abstract class RutasDeSubastaDelCupo extends RutasDelGrupo {

    @SuppressWarnings("checkstyle:ParameterNumber")
    protected RutasDeSubastaDelCupo(
            AdmisionDelGrupo admision,
            SesionDeLaPeticion sesion,
            CU68AceptarIngreso cu68Decision,
            InvitacionesWeb enlaces,
            CU69Invitar invitaciones,
            CanjearInvitacion canjes,
            Consultas consultas,
            HechosDeOtrosServicios afuera,
            BigDecimal afinidad,
            CU69EnlaceDeGrupo enlacesDeGrupo) {
        super(
                admision,
                sesion,
                cu68Decision,
                enlaces,
                invitaciones,
                canjes,
                consultas,
                afuera,
                afinidad,
                enlacesDeGrupo);
    }

    @Override
    @Deprecated(since = "2026-12-02")
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SubastabilidadDelCupo> consultarSubastabilidadDelCupo(UUID grupoId, UUID cupoId) {
        Traza.marcarCasoDeUso("CU-64", cupoId.toString());
        throw OperacionesRetiradas.subasta();
    }

    @Override
    @Deprecated(since = "2026-12-02")
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ElegibilidadParaSubasta> consultarElegibilidadParaSubasta(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-64", grupoId.toString());
        throw OperacionesRetiradas.subasta();
    }

    @Override
    @Deprecated(since = "2026-12-02")
    @Permiso("SERVICIO_ENTREGAS")
    public ResponseEntity<SalidaTraspasoPorSubasta> traspasarCupoPorSubasta(
            UUID grupoId, UUID cupoId, UUID idempotencyKey, EntradaTraspasoPorSubasta cuerpo) {
        Traza.marcarCasoDeUso("CU-64", cupoId.toString());
        throw OperacionesRetiradas.subasta();
    }
}
