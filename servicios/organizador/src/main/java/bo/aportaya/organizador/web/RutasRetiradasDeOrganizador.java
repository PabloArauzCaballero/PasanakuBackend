package bo.aportaya.organizador.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.OperacionRetirada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/**
 * Las 17 operaciones de CU-90, CU-91 y CU-92 que D25 retiro del producto (Pablo, 2026-12-09, confirmada el
 * 2026-12-10): siguen declaradas en el contrato 2.1.0 solo para responder {@code 410 Gone} con su codigo, sin efecto,
 * sin lectura y sin llamar a ningun caso de uso (regla 98.1.3). Conservan el permiso que tenian: sin sesion, 401; sin el
 * permiso, 403; con el, 410.
 */
@SuppressWarnings("deprecation") // el contrato las declara `deprecated: true`: son justo las retiradas
abstract class RutasRetiradasDeOrganizador extends RutasDeEstadoParaServicios {

    /** AP-CU90-08 · postulacion y habilitacion. */
    static final CodigoError CU90_RETIRADA = CodigoError.de(90, 8);

    /** AP-CU91-07 · contrato de organizador. */
    static final CodigoError CU91_RETIRADA = CodigoError.de(91, 7);

    /** AP-CU92-06 · evaluacion de desempeno. */
    static final CodigoError CU92_RETIRADA = CodigoError.de(92, 6);

    private static OperacionRetirada retirada(CodigoError codigo, String que) {
        return new OperacionRetirada(
                codigo,
                "Esta operacion se retiro (D25): " + que
                        + " ya no existe. Quien crea el grupo con KYC aprobado lo administra sin pedir habilitacion.");
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> aceptarHabilitacionBasica() {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> aprobarPostulacion(UUID solicitudId) {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> consultarExpedienteDeHabilitacion(UUID solicitudId) {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("GRUPO_CREAR")
    @PermisoAlternativo("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> consultarHabilitacion(UUID organizadorId) {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> consultarHabilitacionBasica() {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    // Tenia GRUPO_CREAR; una operacion de participante que nombra a otra persona exige declarar su ambito
    // (MatrizDeAutorizacionContratoTest) y esta ya no existe: se cierra con el permiso de plataforma.
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> consultarHabilitacionPersonal(UUID usuarioId) {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> consultarMiExpedienteDeHabilitacion() {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> emitirContrato(UUID organizadorId) {
        throw retirada(CU91_RETIRADA, "el contrato de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> evaluarDesempeno(UUID organizadorId) {
        throw retirada(CU92_RETIRADA, "la evaluacion de desempeno del organizador");
    }

    @Override
    @Permiso("ORGANIZADOR")
    public ResponseEntity<Void> firmarContrato(UUID contratoId) {
        throw retirada(CU91_RETIRADA, "el contrato de organizador");
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> firmarHabilitacionBasica() {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> habilitarOrganizador(UUID organizadorId) {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> listarBandejaDeHabilitaciones() {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> postularOrganizador() {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> rescindirContrato(UUID contratoId) {
        throw retirada(CU91_RETIRADA, "el contrato de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> resolverHabilitacion(UUID solicitudId) {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }

    @Override
    @Permiso("ADMIN_PLATAFORMA")
    public ResponseEntity<Void> revisarHabilitacion(UUID solicitudId) {
        throw retirada(CU90_RETIRADA, "la postulacion y la habilitacion de organizador");
    }
}
