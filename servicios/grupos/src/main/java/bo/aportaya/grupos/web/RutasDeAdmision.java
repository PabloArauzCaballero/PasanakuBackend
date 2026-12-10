package bo.aportaya.grupos.web;

import bo.aportaya.grupos.web.generado.GruposApi;
import bo.aportaya.grupos.web.generado.modelo.DecisionIngreso;
import bo.aportaya.grupos.web.generado.modelo.EntradaDecisionIngreso;
import bo.aportaya.grupos.web.generado.modelo.EntradaSustitucionAdministrador;
import bo.aportaya.grupos.web.generado.modelo.SustitucionAdministrador;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/** Rutas del expediente; el único controlador GruposController las expone. */
abstract class RutasDeAdmision implements GruposApi {
    private final AdmisionDelGrupo admision;
    private final SesionDeLaPeticion sesion;

    protected RutasDeAdmision(AdmisionDelGrupo admision, SesionDeLaPeticion sesion) {
        this.admision = admision;
        this.sesion = sesion;
    }

    /**
     * H2.S1.M8 (supuesto a confirmar con Pablo): ya no hay expediente humano de admision. Quien entra con una invitacion
     * valida lo admite el sistema; proponer y resolver responden 410 sin efecto (contrato 3.1.0). El historial de lo ya
     * decidido sigue siendo de lectura ({@code historialAdmision}).
     */
    @Deprecated
    @Override
    @Permiso("GRUPO_ADMINISTRAR")
    public ResponseEntity<DecisionIngreso> proponerAdmision(
            UUID solicitudId,
            UUID idempotencyKey,
            // Repetido a proposito: sin esto un POST sin cuerpo recibiria 415 en vez del 410 del retiro.
            @org.springframework.web.bind.annotation.RequestBody(required = false) EntradaDecisionIngreso cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(68, 18),
                "La admision ya no se propone: el sistema admite a quien llega con una invitacion valida.");
    }

    /** H2.S1.M8: ver {@link #proponerAdmision}. Backoffice tampoco resuelve admisiones. */
    @Deprecated
    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<DecisionIngreso> resolverAdmision(
            UUID solicitudId,
            UUID idempotencyKey,
            @org.springframework.web.bind.annotation.RequestBody(required = false) EntradaDecisionIngreso cuerpo) {
        throw new OperacionRetirada(
                CodigoError.de(68, 19),
                "La admision ya no se resuelve a mano: el sistema admite a quien llega con una invitacion valida.");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<SustitucionAdministrador> sustituirAdministrador(
            UUID grupoId, UUID idempotencyKey, EntradaSustitucionAdministrador cuerpo) {
        return ResponseEntity.ok(admision.sustituir(grupoId, idempotencyKey, cuerpo, sesion.actual()));
    }

    /**
     * El expediente de decisiones de una solicitud. Tres puertas, y el caso de uso decide sobre el RECURSO:
     * {@code PARTICIPANTE} (cuenta de participante), {@code GRUPO_ADMINISTRAR} (el administrador, que es quien
     * propone y por eso lee su expediente) y {@code SOLICITUD_INGRESO_VER} (backoffice: ADMIN_PLATAFORMA y SOPORTE
     * lo traen sembrado). Antes solo la primera abria la ruta y {@code CU68AceptarIngreso.historial}, que ya admite
     * al backoffice y al administrador, nunca llegaba a ejecutarse para ellos (403 de la guardia, hallado en la
     * corrida real del carril G). La guardia solo deja pasar a quien PUEDE llegar a ser admitido: un participante
     * cualquiera, un administrador de OTRO grupo o quien no tiene ninguno de los tres codigos sigue recibiendo la
     * negativa.
     */
    @Override
    @Permiso("PARTICIPANTE")
    @PermisoAlternativo({"SOLICITUD_INGRESO_VER", "GRUPO_ADMINISTRAR"})
    public ResponseEntity<List<DecisionIngreso>> historialAdmision(UUID solicitudId) {
        return ResponseEntity.ok(admision.historial(solicitudId, sesion.actual(), OrigenDeLaPeticion.ip()));
    }
}
