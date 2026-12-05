package bo.aportaya.kyc.web;

import bo.aportaya.plataforma.dominio.SinContextoDeSesion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;

/**
 * El control de objeto (IDOR/BOLA) del expediente: quien sube las fotos o consulta el estado de la
 * verificacion tiene que ser la persona dueña de ese expediente.
 *
 * <p>Lo acredita con el token que devolvio SU alta ({@link TokenDeAltaFirmado}) o con su propia sesion. Se
 * decide ANTES de leer el archivo y de tocar el almacen o la base, de modo que la respuesta (el
 * {@code 403} de siempre, via {@code AccessDeniedException}) no depende de si el usuario existe. Lo
 * comparten {@code subirDocumento} y {@code consultarEstadoDeVerificacion}: las dos son rutas sin
 * sesion obligatoria y las dos llevan el {@code usuarioId} en la URL.
 *
 * <p>H4.S3.M4 (AMB-F4): se mudo de identidad. El token de alta ahora es el JWT que firma identidad y kyc valida
 * contra su JWKS; la regla «token de ESE usuario o su propia sesion, si no el mismo 403» no cambia.
 */
final class TitularDelExpediente {

    private static final Logger BITACORA = LoggerFactory.getLogger(TitularDelExpediente.class);

    private final TokenDeAltaFirmado tokenDeAlta;
    private final SesionDeLaPeticion sesion;

    TitularDelExpediente(TokenDeAltaFirmado tokenDeAlta, SesionDeLaPeticion sesion) {
        this.tokenDeAlta = tokenDeAlta;
        this.sesion = sesion;
    }

    void exigir(UUID usuarioId, String tokenPresentado) {
        if (esLaSesionDe(usuarioId) || tokenDeAlta.valido(tokenPresentado, usuarioId)) {
            return;
        }
        BITACORA.info("acceso al expediente denegado: ni token de alta de ese usuario ni su sesion");
        throw new AccessDeniedException("acceso al expediente denegado");
    }

    private boolean esLaSesionDe(UUID usuarioId) {
        try {
            return usuarioId.equals(sesion.actual().usuarioId());
        } catch (SinContextoDeSesion sinSesion) {
            return false;
        }
    }
}
