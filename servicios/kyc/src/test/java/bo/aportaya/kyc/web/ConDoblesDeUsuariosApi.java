package bo.aportaya.kyc.web;

import bo.aportaya.kyc.aplicacion.CU02ActualizarFechaExpiracion;
import bo.aportaya.kyc.aplicacion.CU02ConsultarEstadoDeVerificacion;
import bo.aportaya.kyc.aplicacion.CU02GuardarFotoDelExpediente;
import bo.aportaya.kyc.aplicacion.CU02IniciarVerificacion;
import bo.aportaya.kyc.aplicacion.GuardarBorradorOnboarding;
import bo.aportaya.kyc.aplicacion.VerificarTitularidad;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.UUID;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * El corte MVC de {@link UsuariosController} con sus casos de uso doblados y el validador del token de alta doblado.
 *
 * <p>H4.S3.M4: hace las veces del {@code ConDoblesDeIdentidadApi} de identidad para las rutas {@code /usuarios/...}
 * que se mudaron. Las pruebas obtienen cada doble con {@code @Autowired}. El token de alta es un JWT que firma
 * identidad; aca se dobla su validador y la criptografia de verdad (firma, vencimiento, emisor, audiencia, sujeto y
 * proposito) la prueba {@link TokenDeAltaFirmadoTest}. El doble valida SOLO el par (token, usuario) que la prueba
 * declara con {@link #tokenDeAltaDe}; cualquier otro par es invalido, como en el validador real.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@MockitoBean(
        types = {
            CU02GuardarFotoDelExpediente.class,
            CU02ConsultarEstadoDeVerificacion.class,
            CU02ActualizarFechaExpiracion.class,
            CU02IniciarVerificacion.class,
            VerificarTitularidad.class,
            GuardarBorradorOnboarding.class,
            TokenDeAltaFirmado.class
        })
@interface ConDoblesDeUsuariosApi {

    /** El token de alta sintetico que la prueba le da a una persona. */
    static String tokenDeAltaDe(UUID usuario) {
        return "token-de-alta-sintetico-de-" + usuario;
    }

    /** Declara valido el token de alta de cada una de esas personas, y solo para ella. */
    static void aceptarTokensDe(TokenDeAltaFirmado doble, UUID... usuarios) {
        for (UUID usuario : usuarios) {
            org.mockito.Mockito.when(doble.valido(tokenDeAltaDe(usuario), usuario))
                    .thenReturn(true);
        }
    }
}
